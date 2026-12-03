import { render, screen } from '@testing-library/react';
import { plan } from '../test/fixtures';
import { AllocationBar } from './AllocationBar';

describe('AllocationBar', () => {
  it('agrupa por classe (reserva + sobra em Liquidez) e omite classes vazias', () => {
    render(<AllocationBar plan={plan().plan} />);
    // 100 reserva + 45 sobra = 145 de 300 em liquidez; 120 renda fixa; 35 ações; sem FIIs.
    expect(screen.getByTestId('segment-LIQUID')).toHaveStyle({ width: `${(145 / 300) * 100}%` });
    expect(screen.getByTestId('segment-FIXED_INCOME')).toHaveStyle({ width: '40%' });
    expect(screen.queryByTestId('segment-REIT')).not.toBeInTheDocument();
    expect(screen.getByText('Ações/ETFs')).toBeInTheDocument();
  });
});
