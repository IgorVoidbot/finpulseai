import { screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { breakdown, plan } from '../test/fixtures';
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
