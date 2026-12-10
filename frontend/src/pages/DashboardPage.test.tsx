import { screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import type { Account } from '../api/types';
import { breakdown, indeterminate, indeterminatePlan, plan, projection } from '../test/fixtures';
import { renderWithProviders, stubApi } from '../test/render';
import { DashboardPage } from './DashboardPage';

afterEach(() => vi.unstubAllGlobals());

describe('DashboardPage — Saldo Livre', () => {
  it('mostra carregamento e depois o Saldo Livre', async () => {
    stubApi({ 'GET /api/v1/cashflow/safe-balance': { body: breakdown() }, 'GET /api/v1/plan/today': { body: plan() }, 'GET /api/v1/accounts': { body: [] } });
    renderWithProviders(<DashboardPage />);
    expect(screen.getByRole('status', { name: 'Calculando seu Saldo Livre' })).toBeInTheDocument();
    expect(await screen.findByTestId('safe-to-invest')).toHaveTextContent('R$ 2.765,90');
    expect(await screen.findByText('Seu plano de hoje')).toBeInTheDocument();
    // O simulador (Recharts) é carregado sob demanda: com a suíte toda rodando, pode passar de 1 s.
    expect(await screen.findByText('Quanto isso pode virar', {}, { timeout: 5000 })).toBeInTheDocument();
  });

  it('após confirmar o aporte, recarrega o Saldo Livre e o plano', async () => {
    let safeCalls = 0;
    stubApi({
      'GET /api/v1/cashflow/safe-balance': () => ({ body: breakdown({ safeToInvest: ++safeCalls === 1 ? '2765.90' : '2510.90' }) }),
      'GET /api/v1/plan/today': { body: plan() }, 'GET /api/v1/accounts': { body: [] },
      'POST /api/v1/contributions': { status: 201, body: { id: 'c1', totalAmount: '255.00' } },
    });
    renderWithProviders(<DashboardPage />);
    expect(await screen.findByTestId('safe-to-invest')).toHaveTextContent('R$ 2.765,90');
    await userEvent.click(await screen.findByRole('button', { name: 'Já investi esse valor' }));
    await userEvent.click(screen.getByRole('button', { name: /confirmar/i }));
    expect(await screen.findByText('R$ 2.510,90', { selector: '[data-testid="safe-to-invest"]' })).toBeInTheDocument();
  });

  it('mostra erro e permite tentar de novo', async () => {
    let calls = 0;
    stubApi({ 'GET /api/v1/cashflow/safe-balance': () => (++calls === 1
      ? { status: 503, body: { detail: 'Não foi possível obter dados agora.' } }
      : { body: breakdown() }), 'GET /api/v1/plan/today': { body: plan() }, 'GET /api/v1/accounts': { body: [] } });
    renderWithProviders(<DashboardPage />);
    expect(await screen.findByText('Não foi possível obter dados agora.')).toBeInTheDocument();
    await userEvent.click(screen.getByRole('button', { name: /tentar de novo/i }));
    expect(await screen.findByTestId('safe-to-invest')).toBeInTheDocument();
  });
});

describe('DashboardPage — Saldo Livre indeterminado (PRD §12.2, teste f; antecipado da S7-10)', () => {
  const profile = { netSalary: '3500.00', payday: 5, estimateGroceriesMonthly: '900.00', estimateMealsMonthly: '300.00',
    estimateTransportMonthly: null, estimateHealthMonthly: null, reserveMonths: 3, safetyFloor: '50.00',
    safetyPercent: '0.10000000', minContribution: '10.00', targetFixedIncome: '0.60000000', targetEquity: '0.25000000',
    targetReits: '0.15000000', onboardingComplete: true };

  it('sem plano nem valor derivado; informar as estimativas pelo painel recalcula até o valor aparecer', async () => {
    let saved = { ...profile };
    const missing = () => (['TRANSPORT', 'HEALTH'] as const).filter((c) =>
      (c === 'TRANSPORT' ? saved.estimateTransportMonthly : saved.estimateHealthMonthly) === null);
    const puts: Record<string, unknown>[] = [];
    stubApi({
      'GET /api/v1/profile': () => ({ body: saved }),
      'PUT /api/v1/profile': (init) => {
        const body = JSON.parse(String(init.body));
        puts.push(body);
        saved = { ...saved, ...body };
        return { body: saved };
      },
      'GET /api/v1/cashflow/safe-balance': () => ({ body: missing().length ? indeterminate([...missing()]) : breakdown() }),
      'GET /api/v1/plan/today': () => ({ body: missing().length ? indeterminatePlan([...missing()]) : plan() }),
      'GET /api/v1/plan/simulation': { body: projection() },
      'GET /api/v1/accounts': { body: [] },
    });
    renderWithProviders(<DashboardPage />);

    expect(await screen.findByRole('heading', { name: /ainda não dá para calcular com segurança/i })).toBeInTheDocument();
    expect(screen.queryByTestId('safe-to-invest')).not.toBeInTheDocument();
    expect(await screen.findByText(/seu plano aparece aqui/i)).toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'Já investi esse valor' })).not.toBeInTheDocument();

    // Uma categoria de cada vez: a outra continua faltando e o valor segue indeterminado.
    await userEvent.type(screen.getByLabelText(/Transporte/), '200');
    await userEvent.click(screen.getByRole('button', { name: /calcular meu saldo livre/i }));
    expect(puts[0]).toMatchObject({ netSalary: '3500.00', payday: 5, estimateGroceriesMonthly: '900.00',
      estimateMealsMonthly: '300.00', estimateTransportMonthly: '200.00', estimateHealthMonthly: null });
    await waitFor(() => expect(screen.queryByLabelText(/Transporte/)).not.toBeInTheDocument());
    expect(screen.getByLabelText(/Saúde/)).toBeInTheDocument();
    expect(screen.queryByTestId('safe-to-invest')).not.toBeInTheDocument();

    await userEvent.type(screen.getByLabelText(/Saúde/), '0');
    await userEvent.click(screen.getByRole('button', { name: /calcular meu saldo livre/i }));
    expect(await screen.findByTestId('safe-to-invest')).toHaveTextContent('R$ 2.765,90');
    expect(puts[1]).toMatchObject({ estimateTransportMonthly: '200.00', estimateHealthMonthly: '0.00' });
  });

  it('relê o perfil antes de gravar: não devolve ao banco uma estimativa velha do cache (revisão de 10/12/2026)', async () => {
    // O cache tem mercado 900,00; outra aba já subiu para 1.500,00 no servidor.
    let server = { ...profile, estimateGroceriesMonthly: '1500.00' };
    const puts: Record<string, unknown>[] = [];
    stubApi({
      'GET /api/v1/profile': () => ({ body: server }),
      'PUT /api/v1/profile': (init) => {
        const body = JSON.parse(String(init.body));
        puts.push(body);
        server = { ...server, ...body };
        return { body: server };
      },
      'GET /api/v1/cashflow/safe-balance': { body: indeterminate(['TRANSPORT']) },
      'GET /api/v1/plan/today': { body: indeterminatePlan(['TRANSPORT']) },
      'GET /api/v1/plan/simulation': { body: projection() },
      'GET /api/v1/accounts': { body: [] },
    });
    const { queryClient } = renderWithProviders(<DashboardPage />);
    // Como no app (lib/queryClient.ts): o perfil em cache vale 30 s e não é relido ao montar o formulário.
    queryClient.setQueryDefaults(['profile'], { staleTime: 30_000 });
    queryClient.setQueryData(['profile'], profile);
    await userEvent.type(await screen.findByLabelText(/Transporte/), '200');
    await userEvent.click(screen.getByRole('button', { name: /calcular meu saldo livre/i }));
    await waitFor(() => expect(puts).toHaveLength(1));
    expect(puts[0]).toMatchObject({ estimateGroceriesMonthly: '1500.00', estimateTransportMonthly: '200.00' });
    expect(await screen.findByText(/Estimativa salva/)).toHaveAttribute('role', 'status');
  });

  it('o simulador começa num valor genérico, sem relação com o Saldo Livre', async () => {
    stubApi({
      'GET /api/v1/profile': { body: profile },
      'GET /api/v1/cashflow/safe-balance': { body: indeterminate(['TRANSPORT']) },
      'GET /api/v1/plan/today': { body: indeterminatePlan(['TRANSPORT']) },
      'GET /api/v1/plan/simulation': { body: projection() },
      'GET /api/v1/accounts': { body: [] },
    });
    renderWithProviders(<DashboardPage />);
    expect(await screen.findByText('Quanto isso pode virar', {}, { timeout: 5000 })).toBeInTheDocument();
    expect(screen.getByText(/Se você aportar/).textContent).toContain('R$ 100,00');
  });
});

describe('DashboardPage — lançamento manual (S6-03)', () => {
  const checking: Account = { id: 'acc-1', name: 'Corrente', type: 'CHECKING', balance: '5000.00',
    balanceUpdatedAt: '2026-03-10T12:00:00Z', closingDay: null, dueDay: null, version: 0 };

  it('após lançar um gasto, invalida tudo o que depende do saldo e o Início mostra o novo Saldo Livre sem F5', async () => {
    let posted = false;
    const calls = { safe: 0, plan: 0, accounts: 0 };
    stubApi({
      'GET /api/v1/cashflow/safe-balance': () => { calls.safe++;
        return { body: breakdown(posted ? { availableBalance: '4965.00', safeToInvest: '2730.90' } : {}) }; },
      'GET /api/v1/plan/today': () => { calls.plan++; return { body: plan() }; },
      'GET /api/v1/accounts': () => { calls.accounts++; return { body: [checking] }; },
      'POST /api/v1/transactions': (init) => {
        posted = true;
        return { status: 201, body: { id: 't1', accountId: 'acc-1', occurredOn: '2026-03-11', amount: '-35.00',
          description: JSON.parse(init.body as string).description, category: 'LEISURE', categorySource: 'MANUAL',
          source: 'MANUAL' } };
      },
    });
    const { queryClient } = renderWithProviders(<DashboardPage />);
    const invalidate = vi.spyOn(queryClient, 'invalidateQueries');
    expect(await screen.findByTestId('safe-to-invest')).toHaveTextContent('R$ 2.765,90');
    const before = { ...calls };

    await userEvent.click(await screen.findByRole('button', { name: /lançar/i }));
    const dialog = screen.getByRole('dialog', { name: 'Lançar gasto ou entrada' });
    await userEvent.type(within(dialog).getByLabelText('Valor'), '35');
    await userEvent.type(within(dialog).getByLabelText('Descrição'), 'Cinema');
    await userEvent.click(within(dialog).getByRole('button', { name: 'Salvar' }));

    expect(await screen.findByText('R$ 2.730,90', { selector: '[data-testid="safe-to-invest"]' })).toBeInTheDocument();
    expect(screen.getByText('Lançamento salvo. Saldo da conta atualizado.')).toBeInTheDocument();
    const invalidatedKeys = invalidate.mock.calls.map(([filters]) => (filters?.queryKey as string[] | undefined)?.[0]);
    expect(invalidatedKeys).toEqual(expect.arrayContaining(['transactions', 'accounts', 'safe-balance', 'plan', 'simulation']));
    expect(calls.safe).toBeGreaterThan(before.safe);
    expect(calls.plan).toBeGreaterThan(before.plan);
    expect(calls.accounts).toBeGreaterThan(before.accounts);
  });

  it('avisa quando o lançamento é anterior à confirmação do saldo (já está nele)', async () => {
    stubApi({
      'GET /api/v1/cashflow/safe-balance': { body: breakdown() },
      'GET /api/v1/plan/today': { body: plan() },
      'GET /api/v1/accounts': { body: [checking] },
    });
    renderWithProviders(<DashboardPage />);
    await userEvent.click(await screen.findByRole('button', { name: /lançar/i }));
    const dialog = screen.getByRole('dialog', { name: 'Lançar gasto ou entrada' });
    const date = within(dialog).getByLabelText('Data');
    await userEvent.clear(date);
    expect(within(dialog).queryByText(/anterior a/)).not.toBeInTheDocument(); // campo vazio: sem aviso
    await userEvent.type(date, '2026-03-09');
    expect(within(dialog).getByText(/anterior a 10\/03\/2026/)).toBeInTheDocument();
  });
});
