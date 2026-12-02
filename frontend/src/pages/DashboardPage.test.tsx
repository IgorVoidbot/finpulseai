import { screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { breakdown } from '../test/fixtures';
import { renderWithProviders, stubApi } from '../test/render';
import { DashboardPage } from './DashboardPage';

afterEach(() => vi.unstubAllGlobals());

describe('DashboardPage — Saldo Livre', () => {
  it('mostra carregamento e depois o Saldo Livre', async () => {
    stubApi({ 'GET /api/v1/cashflow/safe-balance': { body: breakdown() } });
    renderWithProviders(<DashboardPage />);
    expect(screen.getByRole('status', { name: 'Calculando seu Saldo Livre' })).toBeInTheDocument();
    expect(await screen.findByTestId('safe-to-invest')).toHaveTextContent('R$ 2.765,90');
  });

  it('mostra erro e permite tentar de novo', async () => {
    let calls = 0;
    stubApi({ 'GET /api/v1/cashflow/safe-balance': () => (++calls === 1
      ? { status: 503, body: { detail: 'Não foi possível obter dados agora.' } }
      : { body: breakdown() }) });
    renderWithProviders(<DashboardPage />);
    expect(await screen.findByText('Não foi possível obter dados agora.')).toBeInTheDocument();
    await userEvent.click(screen.getByRole('button', { name: /tentar de novo/i }));
    expect(await screen.findByTestId('safe-to-invest')).toBeInTheDocument();
  });
});
