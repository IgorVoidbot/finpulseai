import { screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import type { Account, Transaction } from '../api/types';
import { renderWithProviders, stubApi } from '../test/render';
import { TransactionsPage } from './TransactionsPage';

afterEach(() => vi.unstubAllGlobals());

const accounts: Account[] = [
  { id: 'acc-1', name: 'Corrente', type: 'CHECKING', balance: '3000.00', balanceUpdatedAt: '2026-03-10T12:00:00Z',
    closingDay: null, dueDay: null },
];
const tx = (id: string, description: string, amount: string, category: Transaction['category']): Transaction => ({
  id, accountId: 'acc-1', occurredOn: '2026-03-09', amount, description, category, categorySource: 'NONE', source: 'CSV',
});
const page = (content: Transaction[]) => ({ content, page: 0, size: 30, totalElements: content.length, totalPages: 1 });

describe('TransactionsPage', () => {
  it('lista transações formatadas e destaca as sem categoria', async () => {
    stubApi({
      'GET /api/v1/accounts': { body: accounts },
      'GET /api/v1/transactions': { body: page([tx('t1', 'PIX CANTINA DA ANA', '-15.00', 'UNCATEGORIZED'),
        tx('t2', 'PAGTO SALARIO', '4500.00', 'INCOME')]) },
    });
    renderWithProviders(<TransactionsPage />);
    const items = within(await screen.findByRole('list', { name: 'Lista de transações' })).getAllByRole('listitem');
    expect(items[0]).toHaveTextContent('-R$ 15,00');
    expect(items[0]).toHaveTextContent('Corrente');
    expect(screen.getByLabelText('Categoria de PIX CANTINA DA ANA')).toHaveValue('UNCATEGORIZED');
    expect(items[1]).toHaveTextContent('R$ 4.500,00');
  });

  it('corrige a categoria aprendendo a regra e informa quantas foram atualizadas', async () => {
    let patched: unknown = null;
    stubApi({
      'GET /api/v1/accounts': { body: accounts },
      'GET /api/v1/transactions': { body: page([tx('t1', 'PIX CANTINA DA ANA', '-15.00', 'UNCATEGORIZED')]) },
      'PATCH /api/v1/transactions/t1/category': (init) => {
        patched = JSON.parse(init.body as string);
        return { body: { transaction: tx('t1', 'PIX CANTINA DA ANA', '-15.00', 'MEALS'), learnedKeyword: 'CANTINA DA ANA', reappliedCount: 2 } };
      },
    });
    renderWithProviders(<TransactionsPage />);
    await userEvent.selectOptions(await screen.findByLabelText('Categoria de PIX CANTINA DA ANA'), 'MEALS');
    expect(await screen.findByText('Regra criada para "CANTINA DA ANA": 2 transações atualizadas.')).toBeInTheDocument();
    expect(patched).toEqual({ category: 'MEALS', learnRule: true });
  });

  it('lança um gasto rápido com valor canônico e fecha o modal', async () => {
    let posted: Record<string, unknown> | null = null;
    stubApi({
      'GET /api/v1/accounts': { body: accounts },
      'GET /api/v1/transactions': { body: page([]) },
      'POST /api/v1/transactions': (init) => {
        posted = JSON.parse(init.body as string);
        return { status: 201, body: tx('t9', 'Padaria', '-12.50', 'GROCERIES') };
      },
    });
    renderWithProviders(<TransactionsPage />);
    expect(await screen.findByText(/Nenhuma transação ainda/)).toBeInTheDocument();
    await userEvent.click(screen.getByRole('button', { name: /lançar/i }));
    const dialog = screen.getByRole('dialog', { name: 'Lançar gasto ou entrada' });
    await userEvent.click(within(dialog).getByRole('button', { name: 'Salvar' }));
    expect(within(dialog).getByText('Informe um valor maior que zero.')).toBeInTheDocument();

    await userEvent.type(within(dialog).getByLabelText('Valor'), '12,5');
    await userEvent.type(within(dialog).getByLabelText('Descrição'), 'Padaria');
    await userEvent.click(within(dialog).getByRole('button', { name: 'Salvar' }));

    expect(await screen.findByText('Lançamento salvo.')).toBeInTheDocument();
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
    expect(posted).toMatchObject({ accountId: 'acc-1', amount: '12.50', direction: 'EXPENSE', description: 'Padaria' });
    expect((posted as unknown as { occurredOn: string }).occurredOn).toMatch(/^\d{4}-\d{2}-\d{2}$/);
  });

  it('importa extrato e mostra o resumo, e mostra o erro com a linha quando o arquivo é inválido', async () => {
    let call = 0;
    stubApi({
      'GET /api/v1/accounts': { body: accounts },
      'GET /api/v1/transactions': { body: page([]) },
      'POST /api/v1/imports': () => (++call === 1
        ? { status: 201, body: { batchId: 'b', format: 'CSV', imported: 6, duplicates: 2, uncategorized: 3, balanceUpdated: false } }
        : { status: 422, body: { title: 'Arquivo inválido', detail: "Data inválida: '32/03/2026' (linha 3)", line: 3 } }),
    });
    renderWithProviders(<TransactionsPage />);
    await userEvent.click(await screen.findByRole('button', { name: /importar extrato/i }));
    const dialog = screen.getByRole('dialog', { name: 'Importar extrato' });

    await userEvent.click(within(dialog).getByRole('button', { name: /importar/i }));
    expect(within(dialog).getByText('Escolha um arquivo .csv ou .ofx.')).toBeInTheDocument();

    const file = new File(['Data;Descricao;Valor\n'], 'extrato.csv', { type: 'text/csv' });
    await userEvent.upload(within(dialog).getByLabelText('Arquivo'), file);
    await userEvent.click(within(dialog).getByRole('button', { name: /importar/i }));
    expect(await within(dialog).findByText(/6 transações novas, 2 já existiam, 3 sem categoria/)).toBeInTheDocument();

    await userEvent.upload(within(dialog).getByLabelText('Arquivo'), file);
    await userEvent.click(within(dialog).getByRole('button', { name: /importar/i }));
    expect(await within(dialog).findByRole('alert')).toHaveTextContent("Data inválida: '32/03/2026' (linha 3)");
  });

  it('fecha o modal com Esc', async () => {
    stubApi({ 'GET /api/v1/accounts': { body: accounts }, 'GET /api/v1/transactions': { body: page([]) } });
    renderWithProviders(<TransactionsPage />);
    await userEvent.click(await screen.findByRole('button', { name: /lançar/i }));
    expect(screen.getByRole('dialog')).toBeInTheDocument();
    await userEvent.keyboard('{Escape}');
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
  });
});
