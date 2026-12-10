import { act, fireEvent, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { Route, Routes } from 'react-router';
import { AppRoutes } from '../App';
import { OnboardingGate } from '../components/OnboardingGate';
import { saveSession } from '../api/session';
import type { Account, Profile } from '../api/types';
import { breakdown, plan } from '../test/fixtures';
import { renderWithProviders, stubApi } from '../test/render';

afterEach(() => vi.unstubAllGlobals());

const emptyProfile: Profile = {
  netSalary: null, payday: null, estimateGroceriesMonthly: null, estimateMealsMonthly: null,
  estimateTransportMonthly: null, estimateHealthMonthly: null, reserveMonths: 3, safetyFloor: '200.00',
  safetyPercent: '0.10000000', minContribution: '50.00', targetFixedIncome: '0.60000000', targetEquity: '0.25000000',
  targetReits: '0.15000000', onboardingComplete: false,
};

/**
 * Backend falso com estado: o perfil só fica completo depois do PUT, e as contas acumulam a cada POST. A confirmação
 * de saldo (`PUT /accounts/{id}/balance`) segue o contrato da S7-12: exige `expectedVersion` e responde 409 se a
 * conta mudou.
 */
function fakeBackend(initialAccounts: Account[] = []) {
  let profile = emptyProfile;
  const accounts: Account[] = [...initialAccounts];
  const posts: unknown[] = [];
  const balancePuts: unknown[] = [];
  const fetchFn = stubApi({
    'GET /api/v1/profile': () => ({ body: profile }),
    'PUT /api/v1/profile': (init) => {
      const body = JSON.parse(init.body as string) as Partial<Profile>;
      profile = { ...profile, ...body, onboardingComplete: true };
      return { body: profile };
    },
    'GET /api/v1/accounts': () => ({ body: accounts }),
    'POST /api/v1/accounts': (init) => {
      const body = JSON.parse(init.body as string) as Account;
      posts.push(body);
      const created = { ...body, id: `acc-${accounts.length + 1}`, balance: body.balance ?? '0.00',
        balanceUpdatedAt: '2026-03-10T12:00:00Z', closingDay: body.closingDay ?? null, dueDay: body.dueDay ?? null,
        version: 0 };
      accounts.push(created);
      return { status: 201, body: created };
    },
    'GET /api/v1/cashflow/safe-balance': { body: breakdown() },
    'GET /api/v1/plan/today': { body: plan() },
  });
  const routes = fetchFn.getMockImplementation()!;
  fetchFn.mockImplementation(async (url: string, init: RequestInit = {}) => {
    const match = /\/api\/v1\/accounts\/([^/]+)\/balance$/.exec(url);
    if (init.method === 'PUT' && match) {
      const body = JSON.parse(init.body as string) as { balance: string; expectedVersion?: number };
      balancePuts.push(body);
      const account = accounts.find((a) => a.id === match[1]);
      if (!account) {
        return new Response(JSON.stringify({ detail: 'Conta não encontrada.' }),
          { status: 404, headers: { 'Content-Type': 'application/problem+json' } });
      }
      if (body.expectedVersion !== account.version) {
        return new Response(JSON.stringify({ detail: 'A conta mudou desde a leitura.' }),
          { status: 409, headers: { 'Content-Type': 'application/problem+json' } });
      }
      account.balance = body.balance;
      account.version += 1;
      return new Response(JSON.stringify(account), { status: 200, headers: { 'Content-Type': 'application/json' } });
    }
    return routes(url, init);
  });
  return { fetchFn, posts, accounts, balancePuts };
}

/** Preenche os 3 passos com o saldo informado e para antes de enviar. */
async function fillOnboarding(checking: string) {
  await userEvent.type(await screen.findByLabelText('Salário líquido mensal'), '4500');
  await userEvent.type(screen.getByLabelText('Dia do pagamento'), '5');
  await userEvent.click(screen.getByRole('button', { name: /continuar/i }));
  await userEvent.type(screen.getByLabelText('Saldo atual da conta corrente'), checking);
  await userEvent.click(screen.getByRole('button', { name: /continuar/i }));
  await userEvent.type(screen.getByLabelText('Mercado'), '900');
}

const existingChecking: Account = { id: 'acc-1', name: 'Conta corrente', type: 'CHECKING', balance: '1500.00',
  balanceUpdatedAt: '2026-03-10T12:00:00Z', closingDay: null, dueDay: null, version: 0 };

// Seletor alterado em 10/12/2026 (relatório do novato): estes fluxos deixam estimativas em branco, então o botão
// final se chama "Preencher depois" (antes, sempre "Ver meu Saldo Livre"). O que os testes conferem não mudou.
describe('Onboarding ponta a ponta (usuário novo)', () => {
  it('com um único envio, aterrissa no Início, permanece lá e não duplica contas', async () => {
    saveSession('token-novo', 3600);
    const backend = fakeBackend();
    renderWithProviders(<AppRoutes />, { route: '/' });

    // O guarda manda o usuário novo para o onboarding.
    await userEvent.type(await screen.findByLabelText('Salário líquido mensal'), '4.500,00');
    await userEvent.type(screen.getByLabelText('Dia do pagamento'), '5');
    await userEvent.click(screen.getByRole('button', { name: /continuar/i }));
    await userEvent.type(screen.getByLabelText('Saldo atual da conta corrente'), '3.000,00');
    await userEvent.type(screen.getByLabelText(/Reserva de emergência/), '1.000');
    await userEvent.click(screen.getByRole('button', { name: /continuar/i }));
    await userEvent.type(screen.getByLabelText('Mercado'), '900');

    const finish = screen.getByRole('button', { name: /preencher depois/i });
    // Envio duplo (Enter duas vezes / clique duplo): o submit do form não respeita o botão desabilitado.
    const form = finish.closest('form') as HTMLFormElement;
    fireEvent.submit(form);
    fireEvent.submit(form);

    expect(await screen.findByTestId('safe-to-invest')).toHaveTextContent('R$ 2.765,90');
    // Dá tempo a qualquer revalidação em segundo plano: continua no Início, sem voltar ao formulário.
    await act(async () => { await new Promise((r) => setTimeout(r, 300)); });
    expect(screen.queryByLabelText('Salário líquido mensal')).not.toBeInTheDocument();
    expect(screen.getByRole('heading', { name: 'Início' })).toBeInTheDocument();

    const puts = backend.fetchFn.mock.calls.filter(([, init]) => (init as RequestInit | undefined)?.method === 'PUT');
    expect(puts).toHaveLength(1);
    expect(backend.posts).toEqual([
      { name: 'Conta corrente', type: 'CHECKING', balance: '3000.00' },
      { name: 'Reserva de emergência', type: 'RESERVE', balance: '1000.00' },
    ]);
  });

  it('falha no meio do envio: a nova tentativa atualiza a conta já criada em vez de duplicar', async () => {
    saveSession('token-novo', 3600);
    const backend = fakeBackend();
    let reserveAttempts = 0;
    const original = backend.fetchFn.getMockImplementation()!;
    backend.fetchFn.mockImplementation(async (url: string, init: RequestInit = {}) => {
      if (init.method === 'POST' && String(init.body).includes('"RESERVE"') && ++reserveAttempts === 1) {
        return new Response(JSON.stringify({ detail: 'Falha temporária.' }), {
          status: 503, headers: { 'Content-Type': 'application/problem+json' } });
      }
      return original(url, init);
    });
    renderWithProviders(<AppRoutes />, { route: '/' });
    await userEvent.type(await screen.findByLabelText('Salário líquido mensal'), '4500');
    await userEvent.type(screen.getByLabelText('Dia do pagamento'), '5');
    await userEvent.click(screen.getByRole('button', { name: /continuar/i }));
    await userEvent.type(screen.getByLabelText('Saldo atual da conta corrente'), '3000');
    await userEvent.type(screen.getByLabelText(/Reserva de emergência/), '1000');
    await userEvent.click(screen.getByRole('button', { name: /continuar/i }));
    await userEvent.click(screen.getByRole('button', { name: /preencher depois/i }));

    expect(await screen.findByRole('alert')).toHaveTextContent('Falha temporária.');
    await userEvent.click(screen.getByRole('button', { name: /preencher depois/i }));

    expect(await screen.findByTestId('safe-to-invest')).toBeInTheDocument();
    expect(backend.accounts.map((a) => a.type)).toEqual(['CHECKING', 'RESERVE']);
    // Expectativa alterada em 08/12/2026 (revisão do Codex, achado 1, R-33): antes exigia 1 PUT, ou seja, a nova
    // tentativa reconfirmava a corrente criada na primeira, com o saldo digitado antes. Ela já está salva: a
    // tentativa retoma do passo que falhou, sem sobrescrever lançamentos feitos nesse meio-tempo.
    expect(backend.balancePuts).toEqual([]);
    expect(backend.accounts[0]?.balance).toBe('3000.00');
  });

  it('gasto lançado em outra aba depois de informar o saldo: não sobrescreve e pede reconfirmação', async () => {
    // Achado 1 da revisão do Codex: a pessoa digita R$ 1.500 e avança; outra aba lança um gasto de R$ 100. Antes, o
    // envio relia a versão nova e confirmava R$ 1.500 com ela (200): o gasto sumia.
    saveSession('token-novo', 3600);
    const backend = fakeBackend([{ ...existingChecking }]);
    renderWithProviders(<AppRoutes />, { route: '/' });
    await fillOnboarding('1500');

    const checking = backend.accounts[0]!;
    checking.balance = '1400.00';
    checking.version = 1;
    await userEvent.click(screen.getByRole('button', { name: /preencher depois/i }));

    expect(await screen.findByRole('alert')).toHaveTextContent(/saldo da conta corrente mudou.*R\$\s1\.400,00/);
    expect(checking.balance).toBe('1400.00');
    expect(backend.balancePuts).toEqual([{ balance: '1500.00', expectedVersion: 0 }]);
    // Volta ao passo do saldo para a pessoa confirmar o valor atual.
    const field = screen.getByLabelText('Saldo atual da conta corrente');
    await userEvent.clear(field);
    await userEvent.type(field, '1400');
    await userEvent.click(screen.getByRole('button', { name: /continuar/i }));
    await userEvent.click(screen.getByRole('button', { name: /preencher depois/i }));

    expect(await screen.findByTestId('safe-to-invest')).toBeInTheDocument();
    expect(backend.balancePuts).toEqual([
      { balance: '1500.00', expectedVersion: 0 },
      { balance: '1400.00', expectedVersion: 1 },
    ]);
    expect(checking.balance).toBe('1400.00');
  });

  it('corrente criada em outra aba durante o onboarding: pede reconfirmação em vez de sobrescrever ou duplicar', async () => {
    saveSession('token-novo', 3600);
    const backend = fakeBackend();
    renderWithProviders(<AppRoutes />, { route: '/' });
    await fillOnboarding('2000');

    backend.accounts.push({ ...existingChecking, balance: '1800.00', version: 3 });
    await userEvent.click(screen.getByRole('button', { name: /preencher depois/i }));

    expect(await screen.findByRole('alert')).toHaveTextContent(/Encontramos uma conta corrente com saldo de R\$\s1\.800,00/);
    expect(backend.accounts.filter((a) => a.type === 'CHECKING')).toHaveLength(1);
    expect(backend.balancePuts).toEqual([]);
    expect(screen.getByLabelText('Saldo atual da conta corrente')).toBeInTheDocument();
  });

  it('falha no meio do envio e a pessoa corrige o saldo: a nova tentativa grava o valor corrigido', async () => {
    // Revisão (bloqueador): digitou 3000 em vez de 300, a reserva falhou, voltou e corrigiu. A correção não pode ser
    // descartada; ela é gravada com a versão devolvida na criação (um lançamento de outra aba ainda daria 409).
    saveSession('token-novo', 3600);
    const backend = fakeBackend();
    let reserveAttempts = 0;
    const original = backend.fetchFn.getMockImplementation()!;
    backend.fetchFn.mockImplementation(async (url: string, init: RequestInit = {}) => {
      if (init.method === 'POST' && String(init.body).includes('"RESERVE"') && ++reserveAttempts === 1) {
        return new Response(JSON.stringify({ detail: 'Falha temporária.' }), {
          status: 503, headers: { 'Content-Type': 'application/problem+json' } });
      }
      return original(url, init);
    });
    renderWithProviders(<AppRoutes />, { route: '/' });
    await userEvent.type(await screen.findByLabelText('Salário líquido mensal'), '4500');
    await userEvent.type(screen.getByLabelText('Dia do pagamento'), '5');
    await userEvent.click(screen.getByRole('button', { name: /continuar/i }));
    await userEvent.type(screen.getByLabelText('Saldo atual da conta corrente'), '3000');
    await userEvent.type(screen.getByLabelText(/Reserva de emergência/), '1000');
    await userEvent.click(screen.getByRole('button', { name: /continuar/i }));
    await userEvent.click(screen.getByRole('button', { name: /preencher depois/i }));
    expect(await screen.findByRole('alert')).toHaveTextContent('Falha temporária.');

    await userEvent.click(screen.getByRole('button', { name: /voltar/i }));
    const field = screen.getByLabelText('Saldo atual da conta corrente');
    await userEvent.clear(field);
    await userEvent.type(field, '300');
    await userEvent.click(screen.getByRole('button', { name: /continuar/i }));
    await userEvent.click(screen.getByRole('button', { name: /preencher depois/i }));

    expect(await screen.findByTestId('safe-to-invest')).toBeInTheDocument();
    expect(backend.balancePuts).toEqual([{ balance: '300.00', expectedVersion: 0 }]);
    expect(backend.accounts.find((a) => a.type === 'CHECKING')?.balance).toBe('300.00');
    expect(backend.accounts.map((a) => a.type)).toEqual(['CHECKING', 'RESERVE']);
  });

  it('revalidação das contas depois do passo do saldo não troca a versão vista', async () => {
    // Revisão (importante): a lista revalidada (ex.: ao reconectar) traz a versão nova. Voltar ao passo do saldo e
    // avançar não pode adotá-la sem a pessoa ver: o envio usa a versão de quando ela chegou ao passo e recebe 409.
    saveSession('token-novo', 3600);
    const backend = fakeBackend([{ ...existingChecking }]);
    const { queryClient } = renderWithProviders(<AppRoutes />, { route: '/' });
    await fillOnboarding('1500');

    const checking = backend.accounts[0]!;
    checking.balance = '1400.00';
    checking.version = 1;
    await act(async () => { await queryClient.refetchQueries({ queryKey: ['accounts'] }); });
    await userEvent.click(screen.getByRole('button', { name: /voltar/i }));
    await userEvent.click(screen.getByRole('button', { name: /continuar/i }));
    await userEvent.click(screen.getByRole('button', { name: /preencher depois/i }));

    expect(await screen.findByRole('alert')).toHaveTextContent(/saldo da conta corrente mudou.*R\$\s1\.400,00/);
    expect(backend.balancePuts).toEqual([{ balance: '1500.00', expectedVersion: 0 }]);
    expect(checking.balance).toBe('1400.00');
  });

  it('corrente apagada durante o onboarding: avisa e a nova tentativa cria outra, sem ficar presa', async () => {
    saveSession('token-novo', 3600);
    const backend = fakeBackend([{ ...existingChecking }]);
    renderWithProviders(<AppRoutes />, { route: '/' });
    await fillOnboarding('1500');

    backend.accounts.splice(0, 1);
    await userEvent.click(screen.getByRole('button', { name: /preencher depois/i }));
    expect(await screen.findByRole('alert')).toHaveTextContent('A conta corrente não foi encontrada.');

    await userEvent.click(screen.getByRole('button', { name: /continuar/i }));
    await userEvent.click(screen.getByRole('button', { name: /preencher depois/i }));
    expect(await screen.findByTestId('safe-to-invest')).toBeInTheDocument();
    expect(backend.posts).toEqual([{ name: 'Conta corrente', type: 'CHECKING', balance: '1500.00' }]);
  });

  it('guarda: com "incompleto" no cache sendo revalidado, espera o servidor em vez de redirecionar', async () => {
    let resolve: (v: Response) => void = () => {};
    vi.stubGlobal('fetch', vi.fn(() => new Promise<Response>((r) => { resolve = r; })));
    const { queryClient } = renderWithProviders(
      <Routes>
        <Route path="/" element={<OnboardingGate><p>Painel</p></OnboardingGate>} />
        <Route path="/boas-vindas" element={<p>Onboarding</p>} />
      </Routes>,
      { route: '/' },
    );
    // Perfil antigo no cache + revalidação pendente (a resposta só chega quando chamarmos resolve).
    await act(async () => {
      queryClient.setQueryData(['profile'], emptyProfile);
      void queryClient.invalidateQueries({ queryKey: ['profile'] });
      // O TanStack Query notifica os componentes num setTimeout(0): espera a nova renderização.
      await new Promise((r) => setTimeout(r, 50));
    });
    expect(screen.queryByText('Onboarding')).not.toBeInTheDocument();
    expect(screen.getByRole('status', { name: 'Carregando seu perfil' })).toBeInTheDocument();
    await act(async () => {
      resolve(new Response(JSON.stringify({ ...emptyProfile, onboardingComplete: true }),
        { status: 200, headers: { 'Content-Type': 'application/json' } }));
    });
    expect(await screen.findByText('Painel')).toBeInTheDocument();
  });
});
