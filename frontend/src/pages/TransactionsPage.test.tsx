import { screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import type { Account, Transaction } from '../api/types';
import { renderWithProviders, stubApi } from '../test/render';
import { TransactionsPage } from './TransactionsPage';

afterEach(() => vi.unstubAllGlobals());

const accounts: Account[] = [
  { id: 'acc-1', name: 'Corrente', type: 'CHECKING', balance: '3000.00', balanceUpdatedAt: '2026-03-10T12:00:00Z',
    closingDay: null, dueDay: null, version: 0 },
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

    // Conta corrente confirmada em 10/03/2026 e lançamento com a data de hoje: o saldo da conta muda.
    expect(await screen.findByText('Lançamento salvo. Saldo da conta atualizado.')).toBeInTheDocument();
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

  it('com cartão cadastrado, pagamento de fatura fica fora das entradas e saídas, com aviso', async () => {
    const card: Account = { ...accounts[0]!, id: 'card-1', name: 'Cartão', type: 'CREDIT_CARD', closingDay: 3, dueDay: 10 };
    stubApi({
      'GET /api/v1/accounts': { body: [...accounts, card] },
      'GET /api/v1/transactions': () => ({ body: page([
        tx('t1', 'PAGTO SALARIO', '4500.00', 'INCOME'), tx('t2', 'LOJA', '-1000.00', 'SHOPPING'),
        tx('t3', 'PAGTO FATURA', '-1000.00', 'CREDIT_CARD_PAYMENT'), tx('t4', 'PAGAMENTO RECEBIDO', '1000.00', 'CREDIT_CARD_PAYMENT'),
      ]) }),
    });
    renderWithProviders(<TransactionsPage />);
    await screen.findByRole('list', { name: 'Lista de transações' });
    expect(await screen.findByText(/2 pagamentos de fatura ficam fora de Entradas e Saídas/)).toBeInTheDocument();
    expect(screen.getByTestId('summary-in')).toHaveTextContent('R$ 4.500,00');
    expect(screen.getByTestId('summary-out')).toHaveTextContent('R$ 1.000,00');
    expect(screen.getByTestId('summary-count')).toHaveTextContent('4');
  });

  // Achado 8 da revisão do Codex (08/12/2026): com GET /accounts falhando, hasCard virava false e o pagamento de
  // fatura voltava a contar como entrada e saída. Sem saber se há cartão, Entradas e Saídas ficam indeterminadas.
  it('contas indisponíveis com pagamento de fatura na lista: Entradas e Saídas indeterminadas, com o motivo', async () => {
    stubApi({
      'GET /api/v1/accounts': { status: 503, body: { detail: 'indisponível' } },
      'GET /api/v1/transactions': () => ({ body: page([
        tx('t1', 'PAGTO SALARIO', '4500.00', 'INCOME'), tx('t2', 'LOJA', '-1000.00', 'SHOPPING'),
        tx('t3', 'PAGTO FATURA', '-1000.00', 'CREDIT_CARD_PAYMENT'), tx('t4', 'PAGAMENTO RECEBIDO', '1000.00', 'CREDIT_CARD_PAYMENT'),
      ]) }),
    });
    renderWithProviders(<TransactionsPage />);
    await screen.findByRole('list', { name: 'Lista de transações' });
    expect(await screen.findByText(/Não foi possível carregar suas contas/)).toBeInTheDocument();
    expect(within(screen.getByTestId('summary-in')).getByText('—')).toBeInTheDocument();
    expect(screen.getByTestId('summary-in')).toHaveTextContent('indeterminado'); // leitor de tela
    expect(screen.getByTestId('summary-out')).toHaveTextContent('indeterminado');
    expect(screen.getByTestId('summary-in')).not.toHaveTextContent('R$');
    expect(screen.getByTestId('summary-count')).toHaveTextContent('4');
    expect(screen.getByRole('button', { name: 'Tentar de novo' })).toBeInTheDocument();
  });

  it('contas ainda carregando com pagamento de fatura: indeterminado, sem mensagem de erro', async () => {
    const fetchMock = stubApi({
      'GET /api/v1/transactions': () => ({ body: page([
        tx('t1', 'PAGTO SALARIO', '4500.00', 'INCOME'), tx('t3', 'PAGTO FATURA', '-1000.00', 'CREDIT_CARD_PAYMENT'),
      ]) }),
    });
    const routed = fetchMock.getMockImplementation()!;
    // As contas nunca respondem: o resumo não pode tratar "ainda não sei" como "não há cartão".
    fetchMock.mockImplementation((url: string, init?: RequestInit) =>
      url.split('?')[0] === '/api/v1/accounts' ? new Promise<Response>(() => {}) : routed(url, init));
    renderWithProviders(<TransactionsPage />);
    await screen.findByRole('list', { name: 'Lista de transações' });
    expect(screen.getByTestId('summary-out')).toHaveTextContent('indeterminado');
    expect(screen.queryByText(/Não foi possível carregar suas contas/)).not.toBeInTheDocument();
  });

  it('contas indisponíveis sem pagamento de fatura na lista: o resumo não depende do cartão', async () => {
    stubApi({
      'GET /api/v1/accounts': { status: 503, body: { detail: 'indisponível' } },
      'GET /api/v1/transactions': () => ({ body: page([
        tx('t1', 'PAGTO SALARIO', '4500.00', 'INCOME'), tx('t2', 'LOJA', '-1000.00', 'SHOPPING'),
      ]) }),
    });
    renderWithProviders(<TransactionsPage />);
    await screen.findByRole('list', { name: 'Lista de transações' });
    expect(await screen.findByTestId('summary-in')).toHaveTextContent('R$ 4.500,00');
    expect(screen.getByTestId('summary-out')).toHaveTextContent('R$ 1.000,00');
    expect(screen.queryByText(/Não foi possível carregar suas contas/)).not.toBeInTheDocument();
  });

  it('sem cartão cadastrado, o pagamento de fatura continua como saída e não há aviso', async () => {
    stubApi({
      'GET /api/v1/accounts': { body: accounts },
      'GET /api/v1/transactions': () => ({ body: page([
        tx('t1', 'PAGTO SALARIO', '4500.00', 'INCOME'), tx('t2', 'PAGTO FATURA', '-1500.00', 'CREDIT_CARD_PAYMENT'),
      ]) }),
    });
    renderWithProviders(<TransactionsPage />);
    await screen.findByRole('list', { name: 'Lista de transações' });
    expect(await screen.findByTestId('summary-out')).toHaveTextContent('R$ 1.500,00');
    expect(screen.queryByText(/fora de Entradas e Saídas/)).not.toBeInTheDocument();
  });

  it('busca na descrição (sem acento), filtra por conta e resume entradas e saídas visíveis', async () => {
    const twoAccounts = [...accounts, { ...accounts[0]!, id: 'acc-2', name: 'Poupança Caixa', type: 'RESERVE' as const }];
    stubApi({
      'GET /api/v1/accounts': { body: twoAccounts },
      'GET /api/v1/transactions': () => ({ body: page([
        tx('t1', 'MERCADO PÃO DOURADO', '-120.40', 'GROCERIES'), tx('t2', 'Mercadinho da Vila', '-9.60', 'GROCERIES'),
        tx('t3', 'PAGTO SALARIO', '4500.00', 'INCOME'), tx('t4', 'NETFLIX', '-39.90', 'LEISURE'),
      ]) }),
    });
    const fetchFn = vi.mocked(fetch);
    renderWithProviders(<TransactionsPage />);
    await screen.findByRole('list', { name: 'Lista de transações' });
    expect(screen.getByTestId('summary-count')).toHaveTextContent('4');
    expect(screen.getByTestId('summary-in')).toHaveTextContent('R$ 4.500,00');
    expect(screen.getByTestId('summary-out')).toHaveTextContent('R$ 169,90');
    // Gasto essencial marcado só nas categorias essenciais.
    const items = within(screen.getByRole('list', { name: 'Lista de transações' })).getAllByRole('listitem');
    expect(items[0]).toHaveTextContent('Gasto essencial');
    expect(items[3]).not.toHaveTextContent('Gasto essencial');

    await userEvent.type(screen.getByLabelText('Buscar na descrição'), 'mercado pao');
    expect(await screen.findByText('Resultados da busca, com os filtros aplicados.')).toBeInTheDocument();
    const found = within(screen.getByRole('list', { name: 'Lista de transações' })).getAllByRole('listitem');
    expect(found).toHaveLength(1);
    expect(found[0]).toHaveTextContent('MERCADO PÃO DOURADO');
    expect(screen.getByTestId('summary-out')).toHaveTextContent('R$ 120,40');
    expect(screen.getByTestId('summary-in')).toHaveTextContent('R$ 0,00');

    await userEvent.selectOptions(screen.getByLabelText('Conta'), 'acc-2');
    await vi.waitFor(() => expect(fetchFn.mock.calls.map((c) => String(c[0])))
      .toContainEqual(expect.stringMatching(/size=200.*accountId=acc-2|accountId=acc-2.*size=200/)));
  });

  it('mostra um toast ao salvar a categoria', async () => {
    stubApi({
      'GET /api/v1/accounts': { body: accounts },
      'GET /api/v1/transactions': { body: page([tx('t1', 'UBER TRIP', '-22.00', 'UNCATEGORIZED')]) },
      'PATCH /api/v1/transactions/t1/category': { body: { transaction: tx('t1', 'UBER TRIP', '-22.00', 'TRANSPORT'),
        learnedKeyword: null, reappliedCount: 0 } },
    });
    renderWithProviders(<TransactionsPage />);
    await userEvent.click(await screen.findByLabelText('Ao corrigir, aplicar a todas do mesmo estabelecimento'));
    await userEvent.selectOptions(screen.getByLabelText('Categoria de UBER TRIP'), 'TRANSPORT');
    expect(await screen.findByText('Categoria salva.')).toBeInTheDocument();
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
