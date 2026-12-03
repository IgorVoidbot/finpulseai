import { screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { Route, Routes } from 'react-router';
import { saveSession } from '../api/session';
import type { Profile } from '../api/types';
import { renderWithProviders, stubApi } from '../test/render';
import { SettingsPage } from './SettingsPage';

afterEach(() => vi.unstubAllGlobals());

const profile: Profile = {
  netSalary: '4500.00', payday: 5, estimateGroceriesMonthly: '900.00', estimateMealsMonthly: null,
  estimateTransportMonthly: null, estimateHealthMonthly: null, reserveMonths: 3, safetyFloor: '200.00',
  safetyPercent: '0.10000000', minContribution: '50.00', targetFixedIncome: '0.60000000', targetEquity: '0.30000000',
  targetReits: '0.10000000', onboardingComplete: true,
};

function setup() {
  saveSession('token-valido', 3600);
  return renderWithProviders(
    <Routes>
      <Route path="/configuracoes" element={<SettingsPage />} />
      <Route path="/entrar" element={<p>Tela de login</p>} />
    </Routes>,
    { route: '/configuracoes' },
  );
}

const baseRoutes = { 'GET /api/v1/profile': { body: profile }, 'GET /api/v1/accounts': { body: [] } };

describe('SettingsPage — exclusão de conta (LGPD)', () => {
  it('só libera a exclusão depois de digitar EXCLUIR; após o 204 limpa a sessão e vai para o login', async () => {
    let deleteCalls = 0;
    stubApi({ ...baseRoutes, 'DELETE /api/v1/me': () => { deleteCalls++; return { status: 204 }; } });
    setup();
    await userEvent.click(await screen.findByRole('button', { name: 'Excluir minha conta' }));
    const dialog = screen.getByRole('dialog', { name: 'Excluir minha conta' });
    const confirm = within(dialog).getByRole('button', { name: 'Excluir definitivamente' });
    expect(confirm).toBeDisabled();

    await userEvent.type(within(dialog).getByLabelText('Digite EXCLUIR para confirmar'), 'excluir');
    expect(confirm).toBeDisabled();
    await userEvent.clear(within(dialog).getByLabelText('Digite EXCLUIR para confirmar'));
    await userEvent.type(within(dialog).getByLabelText('Digite EXCLUIR para confirmar'), 'EXCLUIR');
    expect(confirm).toBeEnabled();
    expect(sessionStorage.getItem('finpulse.token')).toBe('token-valido');

    await userEvent.click(confirm);
    expect(await screen.findByText('Tela de login')).toBeInTheDocument();
    expect(deleteCalls).toBe(1);
    expect(sessionStorage.getItem('finpulse.token')).toBeNull();
  });

  it('mantém a sessão e mostra o erro se a exclusão falhar', async () => {
    stubApi({ ...baseRoutes, 'DELETE /api/v1/me': { status: 503, body: { detail: 'Tente novamente em instantes.' } } });
    setup();
    await userEvent.click(await screen.findByRole('button', { name: 'Excluir minha conta' }));
    const dialog = screen.getByRole('dialog', { name: 'Excluir minha conta' });
    await userEvent.type(within(dialog).getByLabelText('Digite EXCLUIR para confirmar'), 'EXCLUIR');
    await userEvent.click(within(dialog).getByRole('button', { name: 'Excluir definitivamente' }));
    expect(await within(dialog).findByRole('alert')).toHaveTextContent('Tente novamente em instantes.');
    expect(sessionStorage.getItem('finpulse.token')).toBe('token-valido');
  });
});

describe('SettingsPage — perfil', () => {
  it('envia o perfil completo, com alocação em frações e campos não editados preservados', async () => {
    let put: unknown = null;
    stubApi({ ...baseRoutes, 'PUT /api/v1/profile': (init) => { put = JSON.parse(init.body as string); return { body: profile }; } });
    setup();
    const meals = await screen.findByLabelText('Refeições fora / delivery');
    expect(screen.getByLabelText('Salário líquido mensal')).toHaveValue('4.500,00');
    await userEvent.type(meals, '350');
    await userEvent.clear(screen.getByLabelText('Ações %'));
    await userEvent.type(screen.getByLabelText('Ações %'), '35');
    await userEvent.click(screen.getByRole('button', { name: 'Salvar perfil' }));
    expect(screen.getByText('Os três percentuais devem somar 100%.')).toBeInTheDocument();

    await userEvent.clear(screen.getByLabelText('FIIs %'));
    await userEvent.type(screen.getByLabelText('FIIs %'), '5');
    await userEvent.click(screen.getByRole('button', { name: 'Salvar perfil' }));
    expect(await screen.findByText(/Perfil salvo/)).toBeInTheDocument();
    expect(put).toEqual({
      netSalary: '4500.00', payday: 5, estimateGroceriesMonthly: '900.00', estimateMealsMonthly: '350.00',
      estimateTransportMonthly: null, estimateHealthMonthly: null, reserveMonths: 3, safetyFloor: '200.00',
      safetyPercent: '0.10000000', minContribution: '50.00', targetFixedIncome: '0.60', targetEquity: '0.35', targetReits: '0.05',
    });
  });
});
