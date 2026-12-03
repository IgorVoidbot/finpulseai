import { screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import type { Bill } from '../api/types';
import { breakdown } from '../test/fixtures';
import { renderWithProviders, stubApi } from '../test/render';
import { BillsPage } from './BillsPage';

afterEach(() => vi.unstubAllGlobals());

const bills: Bill[] = [
  { id: 'b1', name: 'Luz', amount: '150.00', dueDay: 20, paymentMethod: 'ACCOUNT', matchKeyword: 'ENEL', active: true },
  { id: 'b2', name: 'Aluguel', amount: '1800.00', dueDay: 6, paymentMethod: 'ACCOUNT', matchKeyword: null, active: true },
  { id: 'b3', name: 'Internet', amount: '99.90', dueDay: 15, paymentMethod: 'ACCOUNT', matchKeyword: null, active: true },
  { id: 'b4', name: 'Streaming', amount: '39.90', dueDay: 10, paymentMethod: 'CREDIT_CARD', matchKeyword: null, active: true },
];
// Ciclo 05/03 a 02/04: Luz pendente, Aluguel vencido, Internet já paga (fora da lista), Streaming no cartão.
const cycle = () => breakdown({ bills: [
  { billId: 'b1', name: 'Luz', dueDate: '2026-03-20', amount: '150.00', overdue: false },
  { billId: 'b2', name: 'Aluguel', dueDate: '2026-03-06', amount: '1800.00', overdue: true },
] });

describe('BillsPage', () => {
  it('lista as contas com status do ciclo (vencida primeiro)', async () => {
    stubApi({ 'GET /api/v1/bills': { body: bills }, 'GET /api/v1/cashflow/safe-balance': { body: cycle() } });
    renderWithProviders(<BillsPage />);
    expect(await within(await screen.findByTestId('bill-b2')).findByText('Vencida')).toBeInTheDocument();
    expect(within(screen.getByTestId('bill-b1')).getByText('Pendente')).toBeInTheDocument();
    expect(within(screen.getByTestId('bill-b3')).getByText('Paga')).toBeInTheDocument();
    expect(within(screen.getByTestId('bill-b4')).getByText('No cartão')).toBeInTheDocument();
    const rows = within(screen.getByRole('list', { name: 'Lista de contas fixas' })).getAllByRole('listitem');
    expect(rows[0]).toHaveTextContent('Aluguel');
    expect(rows[0]).toHaveTextContent('R$ 1.800,00');
    const summary = screen.getByRole('list', { name: 'Resumo por status' });
    expect(summary).toHaveTextContent('1 vencida');
    expect(summary).toHaveTextContent('1 pendente');
  });

  it('cria uma conta fixa com valor canônico e recarrega o Saldo Livre', async () => {
    let posted: unknown = null;
    let safeCalls = 0;
    stubApi({
      'GET /api/v1/bills': { body: bills },
      'GET /api/v1/cashflow/safe-balance': () => { safeCalls++; return { body: cycle() }; },
      'POST /api/v1/bills': (init) => {
        posted = JSON.parse(init.body as string);
        return { status: 201, body: { id: 'b9', name: 'Escola', amount: '1234.50', dueDay: 31, paymentMethod: 'ACCOUNT', matchKeyword: null, active: true } };
      },
    });
    renderWithProviders(<BillsPage />);
    await screen.findByTestId('bill-b1');
    await userEvent.click(screen.getByRole('button', { name: /nova conta fixa/i }));
    const dialog = screen.getByRole('dialog', { name: 'Nova conta fixa' });
    await userEvent.click(within(dialog).getByRole('button', { name: 'Adicionar conta fixa' }));
    expect(within(dialog).getByText('Informe um valor maior que zero.')).toBeInTheDocument();
    expect(within(dialog).getByText('Dia entre 1 e 31.')).toBeInTheDocument();

    await userEvent.type(within(dialog).getByLabelText('Nome'), 'Escola');
    await userEvent.type(within(dialog).getByLabelText('Valor'), '1.234,5');
    await userEvent.type(within(dialog).getByLabelText('Dia do vencimento'), '31');
    await userEvent.click(within(dialog).getByRole('button', { name: 'Adicionar conta fixa' }));

    expect(await screen.findByText('Conta fixa adicionada.')).toBeInTheDocument();
    expect(posted).toEqual({ name: 'Escola', amount: '1234.50', dueDay: 31, paymentMethod: 'ACCOUNT', matchKeyword: null, active: true });
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
    expect(safeCalls).toBeGreaterThanOrEqual(2);
  });

  it('edita e exclui uma conta fixa', async () => {
    let put: unknown = null;
    let deleted = false;
    stubApi({
      'GET /api/v1/bills': { body: bills },
      'GET /api/v1/cashflow/safe-balance': { body: cycle() },
      'PUT /api/v1/bills/b1': (init) => { put = JSON.parse(init.body as string); return { body: bills[0] }; },
      'DELETE /api/v1/bills/b3': () => { deleted = true; return { status: 204 }; },
    });
    renderWithProviders(<BillsPage />);
    await userEvent.click(await screen.findByRole('button', { name: 'Editar Luz' }));
    const dialog = screen.getByRole('dialog', { name: 'Editar conta fixa' });
    expect(within(dialog).getByLabelText('Valor')).toHaveValue('150,00');
    await userEvent.click(within(dialog).getByLabelText('Conta ativa'));
    await userEvent.click(within(dialog).getByRole('button', { name: 'Salvar alterações' }));
    expect(await screen.findByText('Conta fixa atualizada.')).toBeInTheDocument();
    expect(put).toEqual({ name: 'Luz', amount: '150.00', dueDay: 20, paymentMethod: 'ACCOUNT', matchKeyword: 'ENEL', active: false });

    await userEvent.click(screen.getByRole('button', { name: 'Excluir Internet' }));
    await userEvent.click(within(screen.getByRole('dialog', { name: 'Excluir conta fixa' })).getByRole('button', { name: /excluir/i }));
    expect(await screen.findByText('Conta fixa excluída.')).toBeInTheDocument();
    expect(deleted).toBe(true);
  });
});
