import { render, screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { breakdown, indeterminate } from '../test/fixtures';
import { renderWithProviders, stubApi } from '../test/render';
import { SafeBalanceCard } from './SafeBalanceCard';

afterEach(() => vi.unstubAllGlobals());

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
    // D-07 (09/12/2026): a conta mostrada é a base em inteiros (R$ 900,00 em 30 dias → 23 dias); antes era
    // "R$ 30,00/dia × 23", com a média arredondada entrando na conta.
    const mercado = within(details).getByText(/Mercado: R\$ 900,00 em 30 dias → 23 dias/).closest('li') as HTMLElement;
    expect(mercado).toHaveTextContent('≈ R$ 30,00/dia');
    expect(mercado).toHaveTextContent('média dos últimos 30 dias');
    expect(mercado).toHaveTextContent('R$ 690,00');
  });

  it('categoria sem dados não mostra uma janela de gasto zero', async () => {
    render(<SafeBalanceCard data={breakdown({
      essentials: [{ category: 'TRANSPORT', dailyAverage: '0.00', days: 23, projected: '0.00', basis: 'NO_DATA',
        baseAmount: '0.00', baseDays: 30 }],
    })} />);
    await userEvent.click(screen.getByText(/Gastos essenciais/));
    const item = screen.getByText(/Transporte:/).closest('li') as HTMLElement;
    expect(item).toHaveTextContent('sem dados: informe uma estimativa no seu perfil');
    expect(item).not.toHaveTextContent('em 30 dias');
    expect(item).not.toHaveTextContent('/dia');
  });

  it('D-07: o total da categoria não vem da média arredondada (R$ 100,00 em 30 dias → R$ 76,67 em 23)', async () => {
    render(<SafeBalanceCard data={breakdown({
      essentials: [{ category: 'GROCERIES', dailyAverage: '3.33', days: 23, projected: '76.67', basis: 'ESTIMATE',
        baseAmount: '100.00', baseDays: 30 }],
    })} />);
    await userEvent.click(screen.getByText(/Gastos essenciais/));
    const item = screen.getByText(/Mercado: R\$ 100,00 em 30 dias → 23 dias/).closest('li') as HTMLElement;
    expect(item).toHaveTextContent('≈ R$ 3,33/dia');
    expect(item).toHaveTextContent('sua estimativa');
    expect(item).toHaveTextContent('R$ 76,67');
    expect(item).not.toHaveTextContent('× 23');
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

  describe('indeterminado (PRD §12.2, critério I3; antecipado da S7-10)', () => {
    const profileRoute = { 'GET /api/v1/profile': { body: { netSalary: '3500.00', payday: 5 } } };

    it('não mostra nenhum valor de Saldo Livre e diz o que falta, por categoria', async () => {
      stubApi(profileRoute);
      renderWithProviders(<SafeBalanceCard data={indeterminate(['TRANSPORT', 'HEALTH'])} />);
      expect(screen.queryByTestId('safe-to-invest')).not.toBeInTheDocument();
      expect(screen.getByRole('heading', { name: /ainda não dá para calcular com segurança/i })).toBeInTheDocument();
      expect(screen.queryByText('R$ 0,00')).not.toBeInTheDocument();
      // Nenhuma linha de total de Saldo Livre nem de margem: ambos dependem do que falta.
      expect(screen.queryByText('Margem de segurança')).not.toBeInTheDocument();
      expect(screen.queryByText('Saldo Livre', { selector: 'span' })).not.toBeInTheDocument();
      expect(screen.getByLabelText(/Transporte/)).toBeInTheDocument();
      expect(screen.getByLabelText(/Saúde/)).toBeInTheDocument();
      expect(screen.queryByLabelText(/Mercado/)).not.toBeInTheDocument();
    });

    it('agrupa a informação: sem a pilha de avisos "Estimativa ausente" e "Pouco histórico"', () => {
      stubApi(profileRoute);
      renderWithProviders(<SafeBalanceCard data={indeterminate(['GROCERIES', 'MEALS', 'TRANSPORT', 'HEALTH'])} />);
      expect(screen.queryByText('Estimativa ausente')).not.toBeInTheDocument();
      expect(screen.queryByText('Pouco histórico')).not.toBeInTheDocument();
    });

    it('mostra o que já se sabe e mantém o aviso de déficit mínimo', () => {
      stubApi(profileRoute);
      renderWithProviders(<SafeBalanceCard data={indeterminate(['TRANSPORT'], {
        warnings: [{ code: 'COMMITMENTS_EXCEED_BALANCE', amount: '100.00',
          message: 'Seus compromissos já conhecidos até o próximo salário superam o saldo em pelo menos R$ 100,00.' }],
      })} />);
      const row = (label: string) => screen.getByText(label).closest('li') as HTMLElement;
      expect(row('Saldo em conta corrente')).toHaveTextContent('+R$ 5.000,00');
      expect(row('Faturas do cartão até o salário')).toHaveTextContent('−R$ 800,00');
      expect(row('Contas fixas pendentes')).toHaveTextContent('−R$ 150,00');
      expect(row('Gastos essenciais (23 dias)')).toHaveTextContent('a informar');
      expect(screen.getByRole('alert')).toHaveTextContent('pelo menos R$ 100,00');
    });
  });
});
