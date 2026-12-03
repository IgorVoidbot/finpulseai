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

/** Backend falso com estado: o perfil só fica completo depois do PUT, e as contas acumulam a cada POST. */
function fakeBackend() {
  let profile = emptyProfile;
  const accounts: Account[] = [];
  const posts: unknown[] = [];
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
        balanceUpdatedAt: '2026-03-10T12:00:00Z', closingDay: body.closingDay ?? null, dueDay: body.dueDay ?? null };
      accounts.push(created);
      return { status: 201, body: created };
    },
    'GET /api/v1/cashflow/safe-balance': { body: breakdown() },
    'GET /api/v1/plan/today': { body: plan() },
  });
  return { fetchFn, posts, accounts };
}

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

    const finish = screen.getByRole('button', { name: /ver meu saldo livre/i });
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
      if (init.method === 'PUT' && url.includes('/accounts/')) {
        return new Response(JSON.stringify(backend.accounts[0]), { status: 200, headers: { 'Content-Type': 'application/json' } });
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
    await userEvent.click(screen.getByRole('button', { name: /ver meu saldo livre/i }));

    expect(await screen.findByRole('alert')).toHaveTextContent('Falha temporária.');
    await userEvent.click(screen.getByRole('button', { name: /ver meu saldo livre/i }));

    expect(await screen.findByTestId('safe-to-invest')).toBeInTheDocument();
    expect(backend.accounts.map((a) => a.type)).toEqual(['CHECKING', 'RESERVE']);
    const accountPuts = backend.fetchFn.mock.calls.filter(([u, i]) => (i as RequestInit | undefined)?.method === 'PUT'
      && String(u).includes('/accounts/'));
    expect(accountPuts).toHaveLength(1);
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
