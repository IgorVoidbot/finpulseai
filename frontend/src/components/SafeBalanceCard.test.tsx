import { render, screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { breakdown } from '../test/fixtures';
import { SafeBalanceCard } from './SafeBalanceCard';

describe('SafeBalanceCard', () => {
  it('mostra o Saldo Livre em destaque e cada dedução formatada', () => {
    render(<SafeBalanceCard data={breakdown()} />);
    expect(screen.getByTestId('safe-to-invest')).toHaveTextContent('R$ 2.765,90');
    expect(screen.getByText('Próximo salário em 02/04/2026 · 23 dias', { exact: false })).toBeInTheDocument();
    const row = (label: string) => screen.getByText(label).closest('li') as HTMLElement;
    expect(row('Saldo em conta corrente')).toHaveTextContent('+R$ 5.000,00');
    expect(row('Faturas do cartão até o salário')).toHaveTextContent('−R$ 800,00');
    expect(row('Contas fixas pendentes')).toHaveTextContent('−R$ 150,00');
    expect(row('Gastos essenciais (23 dias)')).toHaveTextContent('−R$ 1.081,00');
    expect(row('Margem de segurança')).toHaveTextContent('−R$ 203,10');
  });

  it('abre o detalhe dos gastos essenciais com a conta reproduzível', async () => {
    render(<SafeBalanceCard data={breakdown()} />);
    const summary = screen.getByText('Gastos essenciais (23 dias)');
    const details = summary.closest('details') as HTMLDetailsElement;
    expect(details.open).toBe(false);
    await userEvent.click(summary);
    expect(details.open).toBe(true);
    const mercado = within(details).getByText(/Mercado: R\$ 30,00\/dia × 23/).closest('li') as HTMLElement;
    expect(mercado).toHaveTextContent('média dos últimos 30 dias');
    expect(mercado).toHaveTextContent('R$ 690,00');
  });

  it('renderiza déficit, fatura aberta e saldo desatualizado, do mais grave ao mais leve', () => {
    render(<SafeBalanceCard data={breakdown({
      safeToInvest: '0.00', availableBalance: '-200.00',
      invoices: [{ cardId: 'c1', cardName: 'Nubank', closingDate: '2026-04-03', dueDate: '2026-04-10', total: '180.00',
        paid: '0.00', pending: '180.00', open: true, overdue: false }],
      warnings: [
        { code: 'STALE_BALANCE', message: 'O saldo de "Corrente" não é atualizado desde 01/03/2026.', amount: null },
        { code: 'OPEN_INVOICE', message: 'A fatura de "Nubank" (vence em 10/04/2026) ainda está aberta: novas compras no crédito reduzem este Saldo Livre.', amount: '180.00' },
        { code: 'COMMITMENTS_EXCEED_BALANCE', message: 'Seus compromissos até o próximo salário superam o saldo em R$ 2.434,10.', amount: '2434.10' },
      ],
    })} />);
    const items = within(screen.getByRole('list', { name: 'Avisos' })).getAllByRole('listitem');
    expect(items[0]).toHaveTextContent('Rombo previsto até o salário');
    expect(items[0]).toHaveTextContent('Faltam R$ 2.434,10');
    expect(items[1]).toHaveTextContent('Fatura ainda aberta');
    expect(items[2]).toHaveTextContent('Saldo desatualizado');
    expect(screen.getByRole('alert')).toHaveTextContent('Rombo previsto');
    expect(screen.getByText('aberta')).toBeInTheDocument();
    expect(screen.getByTestId('safe-to-invest')).toHaveTextContent('R$ 0,00');
  });

  it('cartão sem dados recentes: a linha de faturas diz "sem dados recentes" em vez de R$ 0,00 (R-36)', () => {
    render(<SafeBalanceCard data={breakdown({
      invoicesTotal: '0.00', invoices: [],
      warnings: [{ code: 'CARD_WITHOUT_RECENT_DATA', amount: null,
        message: 'Não há compras do cartão "Cartão" nos últimos 30 dias: a fatura pode estar subestimada. Importe a fatura do cartão.' }],
    })} />);
    const row = screen.getByText('Faturas do cartão até o salário').closest('li') as HTMLElement;
    expect(row).toHaveTextContent('sem dados recentes');
    expect(row).not.toHaveTextContent('R$ 0,00');
    expect(screen.getByText('Cartão sem dados recentes')).toBeInTheDocument();
  });

  it('conta no cartão sem cartão cadastrado: a linha de faturas mantém R$ 0,00 (não há cartão)', () => {
    render(<SafeBalanceCard data={breakdown({
      invoicesTotal: '0.00', invoices: [],
      warnings: [{ code: 'CARD_BILL_WITHOUT_CARD', amount: null,
        message: 'Há contas fixas no cartão, mas nenhum cartão cadastrado: elas entram como compromisso.' }],
    })} />);
    const row = screen.getByText('Faturas do cartão até o salário').closest('li') as HTMLElement;
    expect(row).toHaveTextContent('−R$ 0,00');
    expect(screen.getByText('Conta no cartão sem cartão cadastrado')).toBeInTheDocument();
  });
});
