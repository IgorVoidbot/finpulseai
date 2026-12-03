import { screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { Route, Routes } from 'react-router';
import { renderWithProviders } from '../test/render';
import { WarningList } from './WarningList';

describe('WarningList', () => {
  it('aviso de conta vencida leva para Contas fixas', async () => {
    renderWithProviders(
      <Routes>
        <Route path="/" element={<WarningList warnings={[{ code: 'OVERDUE_BILL', message: 'A conta "Luz" venceu em 05/03/2026.', amount: '150.00' }]} />} />
        <Route path="/contas-fixas" element={<p>Página de contas fixas</p>} />
      </Routes>,
    );
    const link = screen.getByRole('link', { name: /Conta vencida/ });
    expect(link).toHaveAttribute('href', '/contas-fixas');
    await userEvent.click(link);
    expect(await screen.findByText('Página de contas fixas')).toBeInTheDocument();
  });
});
