import { keepPreviousData, useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { Search, ShieldCheck } from 'lucide-react';
import { useCallback, useMemo, useState } from 'react';
import { ApiError } from '../api/client';
import { accountsApi, transactionsApi } from '../api/endpoints';
import type { TransactionCategory } from '../api/types';
import { QuickActions } from '../components/QuickActions';
import { Alert } from '../components/ui/Alert';
import { Button } from '../components/ui/Button';
import { Card, GLASS } from '../components/ui/Card';
import { SELECT_CLASS } from '../components/ui/SelectField';
import { ErrorState, LoadingCard } from '../components/ui/States';
import { FIELD_BOX } from '../components/ui/TextField';
import { Toast } from '../components/ui/Toast';
import { formatBRL, formatShortDate, signOf } from '../lib/format';
import { invalidateFinancialData } from '../lib/invalidate';
import { CATEGORY_LABELS } from '../lib/labels';
import { plural } from '../lib/plural';
import { ESSENTIAL_CATEGORIES, normalize, summarize } from '../lib/transactions';
import { useDebouncedValue } from '../lib/useDebouncedValue';

const PAGE_SIZE = 30;
/** Com busca ativa, pede o máximo do backend (200) para filtrar a descrição aqui; o backend não busca por texto. */
const SEARCH_PAGE_SIZE = 200;
const ALL_CATEGORIES = Object.keys(CATEGORY_LABELS) as TransactionCategory[];
export function TransactionsPage() {
  const queryClient = useQueryClient();
  const [page, setPage] = useState(0);
  const [category, setCategory] = useState<TransactionCategory | ''>('');
  const [accountId, setAccountId] = useState('');
  const [search, setSearch] = useState('');
  const [learnRule, setLearnRule] = useState(true);
  const [toast, setToast] = useState<string | null>(null);
  const [error, setError] = useState<string | null>(null);
  const dismiss = useCallback(() => setToast(null), []);
  const term = useDebouncedValue(search.trim(), 250);
  const searching = term.length > 0;

  const accounts = useQuery({ queryKey: ['accounts'], queryFn: accountsApi.list });
  const list = useQuery({
    queryKey: ['transactions', searching ? 'search' : page, category, accountId],
    queryFn: () => transactionsApi.list({ page: searching ? 0 : page, size: searching ? SEARCH_PAGE_SIZE : PAGE_SIZE,
      ...(category ? { category } : {}), ...(accountId ? { accountId } : {}) }),
    placeholderData: keepPreviousData,
  });

  const visible = useMemo(() => {
    const content = list.data?.content ?? [];
    if (!searching) return content;
    const needle = normalize(term);
    return content.filter((t) => normalize(t.description).includes(needle));
  }, [list.data, searching, term]);
  // Desconhecido não é "sem cartão": sem a lista de contas, o resumo não decide sobre o pagamento de fatura. Contas já
  // carregadas (mesmo com uma atualização posterior falhando) bastam, coerente com o seletor de conta abaixo.
  const hasCard = accounts.data !== undefined ? accounts.data.some((a) => a.type === 'CREDIT_CARD') : null;
  const summary = useMemo(() => summarize(visible, hasCard), [visible, hasCard]);

  const recategorize = useMutation({
    mutationFn: ({ id, category: c }: { id: string; category: TransactionCategory }) =>
      transactionsApi.updateCategory(id, c, learnRule),
    onSuccess: async (res) => {
      setError(null);
      setToast(res.learnedKeyword
        ? `Regra criada para "${res.learnedKeyword}": ${res.reappliedCount} ${res.reappliedCount === 1 ? 'transação atualizada' : 'transações atualizadas'}.`
        : 'Categoria salva.');
      await invalidateFinancialData(queryClient);
    },
    onError: (err) => setError(err instanceof ApiError ? err.message : 'Não foi possível atualizar.'),
  });

  const accountName = (id: string) => accounts.data?.find((a) => a.id === id)?.name ?? '';
  const filtered = Boolean(category || accountId || searching);

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-end justify-between gap-3">
        <div>
          <h1 className="text-2xl font-bold tracking-tight text-slate-50">Transações</h1>
          <p className="text-sm text-slate-400">Corrija categorias para o Saldo Livre aprender seus gastos.</p>
        </div>
        <QuickActions onSaved={setToast} />
      </div>

      <section aria-label="Resumo" className="grid grid-cols-1 gap-2 sm:grid-cols-3 sm:gap-3">
        {[
          { label: 'Transações', value: String(summary.count), tone: 'text-slate-50', testid: 'summary-count' },
          { label: 'Entradas', value: summary.inflows === null ? null : formatBRL(summary.inflows), tone: 'text-emerald-300', testid: 'summary-in' },
          { label: 'Saídas', value: summary.outflows === null ? null : formatBRL(summary.outflows), tone: 'text-rose-200', testid: 'summary-out' },
        ].map((s) => (
          <div key={s.label} className={`${GLASS} flex items-baseline justify-between gap-3 px-4 py-2.5 sm:block sm:p-4`}>
            <p className="text-xs text-slate-400">{s.label}</p>
            <p data-testid={s.testid} className={`min-w-0 break-words text-right text-base font-semibold sm:mt-1 sm:text-left sm:text-lg tabular ${s.tone}`}>
              {s.value ?? <><span aria-hidden>—</span><span className="sr-only">indeterminado</span></>}
            </p>
          </div>
        ))}
        <p className="text-xs text-slate-400 sm:col-span-3 sm:-mt-1">
          {searching ? 'Resultados da busca' : 'Página atual'}{filtered ? ', com os filtros aplicados' : ''}.
          {summary.billPayments > 0
            && ` ${plural(summary.billPayments, 'pagamento de fatura fica', 'pagamentos de fatura ficam')} fora de Entradas e Saídas (movimento entre suas contas); os gastos são as compras do cartão.`}
          {summary.inflows === null && accounts.isError && (
            <>
              {' Não foi possível carregar suas contas, então não dá para saber se os pagamentos de fatura contam. '}
              <button type="button" onClick={() => void accounts.refetch()} disabled={accounts.isFetching}
                className="font-medium text-emerald-300 underline underline-offset-2 hover:text-emerald-200 focus-visible:outline focus-visible:outline-2 focus-visible:outline-emerald-300 disabled:opacity-60">
                Tentar de novo
              </button>
            </>
          )}
        </p>
      </section>

      <Card>
        <div className="grid gap-3 sm:grid-cols-3">
          <div>
            <label htmlFor="tx-search" className="mb-1.5 block text-sm font-medium text-slate-300">Buscar na descrição</label>
            <div className={`${FIELD_BOX} border-white/10`}>
              <Search className="ml-3 size-4 shrink-0 text-slate-400" aria-hidden />
              <input id="tx-search" type="search" value={search} onChange={(e) => setSearch(e.target.value)}
                placeholder="Ex.: mercado, uber"
                className="w-full bg-transparent px-3 py-2 text-base text-slate-50 outline-none placeholder:text-slate-400" />
            </div>
          </div>
          <label className="text-sm">
            <span className="mb-1.5 block font-medium text-slate-300">Conta</span>
            <select value={accountId} onChange={(e) => { setPage(0); setAccountId(e.target.value); }}
              className={`${SELECT_CLASS} border-white/10`}>
              <option value="">Todas as contas</option>
              {accounts.data?.map((a) => <option key={a.id} value={a.id}>{a.name}</option>)}
            </select>
          </label>
          <label className="text-sm">
            <span className="mb-1.5 block font-medium text-slate-300">Categoria</span>
            <select value={category} onChange={(e) => { setPage(0); setCategory(e.target.value as TransactionCategory | ''); }}
              className={`${SELECT_CLASS} border-white/10`}>
              <option value="">Todas</option>
              {ALL_CATEGORIES.map((c) => <option key={c} value={c}>{CATEGORY_LABELS[c]}</option>)}
            </select>
          </label>
        </div>
        <label className="mt-3 flex min-h-11 items-center gap-2 text-sm text-slate-300">
          <input type="checkbox" className="size-5 accent-emerald-500" checked={learnRule} onChange={(e) => setLearnRule(e.target.checked)} />
          Ao corrigir, aplicar a todas do mesmo estabelecimento
        </label>
        {error && <div className="mt-3"><Alert tone="danger">{error}</Alert></div>}

        <div className="mt-3">
          {list.isPending && <LoadingCard label="Carregando transações" />}
          {list.isError && <ErrorState message={list.error.message} onRetry={() => void list.refetch()} />}
          {list.isSuccess && visible.length === 0 && (
            <p className="py-10 text-center text-sm text-slate-400">
              {filtered ? 'Nenhuma transação com esses filtros.' : 'Nenhuma transação ainda. Importe um extrato ou lance um gasto.'}
            </p>
          )}
          {list.isSuccess && visible.length > 0 && (
            <ul className="divide-y divide-white/[0.06]" aria-label="Lista de transações">
              {visible.map((t) => (
                <li key={t.id} className="flex flex-wrap items-center justify-between gap-2 py-3">
                  <div className="min-w-0 basis-full sm:basis-0 sm:flex-1">
                    <p className="truncate text-sm font-medium text-slate-100">{t.description}</p>
                    <p className="flex flex-wrap items-center gap-x-1.5 text-xs text-slate-400">
                      {formatShortDate(t.occurredOn)} · {accountName(t.accountId)}
                      {ESSENTIAL_CATEGORIES.has(t.category) && signOf(t.amount) < 0 && (
                        <span className="inline-flex items-center gap-1 text-cyan-300/80" title="Entra na projeção de gastos essenciais do Saldo Livre">
                          · <ShieldCheck className="size-3" aria-hidden /> Gasto essencial
                        </span>
                      )}
                    </p>
                  </div>
                  <select aria-label={`Categoria de ${t.description}`} value={t.category}
                    disabled={recategorize.isPending}
                    onChange={(e) => recategorize.mutate({ id: t.id, category: e.target.value as TransactionCategory })}
                    className={`min-h-11 min-w-0 flex-1 rounded-lg border sm:max-w-40 sm:flex-none bg-white/[0.03] px-2 text-xs text-slate-100 ${t.category === 'UNCATEGORIZED'
                      ? 'border-amber-400/60' : 'border-white/10'}`}>
                    {ALL_CATEGORIES.map((c) => <option key={c} value={c}>{CATEGORY_LABELS[c]}</option>)}
                  </select>
                  <span className={`min-w-28 shrink-0 text-right text-sm font-semibold tabular ${signOf(t.amount) < 0 ? 'text-slate-100' : 'text-emerald-300'}`}>
                    {formatBRL(t.amount)}
                  </span>
                </li>
              ))}
            </ul>
          )}
          {list.isSuccess && searching && list.data.totalElements > SEARCH_PAGE_SIZE && (
            <p className="mt-2 text-xs text-slate-400">
              A busca considera as {plural(SEARCH_PAGE_SIZE, 'transação', 'transações')} mais recentes. Use os filtros para refinar.
            </p>
          )}
          {list.isSuccess && !searching && list.data.totalPages > 1 && (
            <nav aria-label="Paginação" className="mt-3 flex items-center justify-between">
              <Button variant="ghost" disabled={page === 0} onClick={() => setPage(page - 1)}>Anterior</Button>
              <span className="text-xs text-slate-400">Página {page + 1} de {list.data.totalPages}</span>
              <Button variant="ghost" disabled={page + 1 >= list.data.totalPages} onClick={() => setPage(page + 1)}>Próxima</Button>
            </nav>
          )}
        </div>
      </Card>
      <Toast message={toast} onDismiss={dismiss} />
    </div>
  );
}
