import { keepPreviousData, useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { FileUp, Plus } from 'lucide-react';
import { useState } from 'react';
import { ApiError } from '../api/client';
import { accountsApi, transactionsApi } from '../api/endpoints';
import type { TransactionCategory } from '../api/types';
import { ImportForm } from '../components/ImportForm';
import { QuickEntryForm } from '../components/QuickEntryForm';
import { Alert } from '../components/ui/Alert';
import { Button } from '../components/ui/Button';
import { Card } from '../components/ui/Card';
import { Modal } from '../components/ui/Modal';
import { ErrorState, LoadingCard } from '../components/ui/States';
import { formatBRL, formatShortDate, signOf } from '../lib/format';
import { invalidateFinancialData } from '../lib/invalidate';
import { CATEGORY_LABELS } from '../lib/labels';

const PAGE_SIZE = 30;
const ALL_CATEGORIES = Object.keys(CATEGORY_LABELS) as TransactionCategory[];

export function TransactionsPage() {
  const queryClient = useQueryClient();
  const [page, setPage] = useState(0);
  const [filter, setFilter] = useState<TransactionCategory | ''>('');
  const [learnRule, setLearnRule] = useState(true);
  const [modal, setModal] = useState<'entry' | 'import' | null>(null);
  const [feedback, setFeedback] = useState<string | null>(null);

  const accounts = useQuery({ queryKey: ['accounts'], queryFn: accountsApi.list });
  const list = useQuery({
    queryKey: ['transactions', page, filter],
    queryFn: () => transactionsApi.list({ page, size: PAGE_SIZE, ...(filter ? { category: filter } : {}) }),
    placeholderData: keepPreviousData,
  });

  const recategorize = useMutation({
    mutationFn: ({ id, category }: { id: string; category: TransactionCategory }) =>
      transactionsApi.updateCategory(id, category, learnRule),
    onSuccess: async (res) => {
      setFeedback(res.learnedKeyword
        ? `Regra criada para "${res.learnedKeyword}": ${res.reappliedCount} ${res.reappliedCount === 1 ? 'transação atualizada' : 'transações atualizadas'}.`
        : 'Categoria atualizada.');
      await invalidateFinancialData(queryClient);
    },
    onError: (err) => setFeedback(err instanceof ApiError ? err.message : 'Não foi possível atualizar.'),
  });

  const accountName = (id: string) => accounts.data?.find((a) => a.id === id)?.name ?? '';

  return (
    <div className="space-y-4">
      <div className="flex flex-wrap items-center justify-between gap-2">
        <h1 className="text-xl font-bold">Transações</h1>
        <div className="flex gap-2">
          <Button variant="secondary" onClick={() => setModal('import')} disabled={!accounts.data?.length}>
            <FileUp className="size-4" aria-hidden /> Importar extrato
          </Button>
          <Button onClick={() => setModal('entry')} disabled={!accounts.data?.length}>
            <Plus className="size-4" aria-hidden /> Lançar
          </Button>
        </div>
      </div>

      <Card>
        <div className="flex flex-wrap items-end justify-between gap-3">
          <label className="text-sm">
            <span className="mb-1 block font-medium text-slate-700">Filtrar por categoria</span>
            <select value={filter} onChange={(e) => { setPage(0); setFilter(e.target.value as TransactionCategory | ''); }}
              className="min-h-11 rounded-xl bg-white px-3 ring-1 ring-slate-300">
              <option value="">Todas</option>
              {ALL_CATEGORIES.map((c) => <option key={c} value={c}>{CATEGORY_LABELS[c]}</option>)}
            </select>
          </label>
          <label className="flex min-h-11 items-center gap-2 text-sm text-slate-700">
            <input type="checkbox" className="size-5 accent-brand-700" checked={learnRule} onChange={(e) => setLearnRule(e.target.checked)} />
            Ao corrigir, aplicar a todas do mesmo estabelecimento
          </label>
        </div>
        {feedback && <div className="mt-3"><Alert tone="info">{feedback}</Alert></div>}

        <div className="mt-3">
          {list.isPending && <LoadingCard label="Carregando transações" />}
          {list.isError && <ErrorState message={list.error.message} onRetry={() => void list.refetch()} />}
          {list.isSuccess && list.data.content.length === 0 && (
            <p className="py-8 text-center text-sm text-slate-600">
              Nenhuma transação {filter ? 'nesta categoria' : 'ainda'}. Importe um extrato ou lance um gasto.
            </p>
          )}
          {list.isSuccess && list.data.content.length > 0 && (
            <ul className="divide-y divide-slate-100" aria-label="Lista de transações">
              {list.data.content.map((t) => (
                <li key={t.id} className="flex flex-wrap items-center justify-between gap-2 py-3">
                  <div className="min-w-0 flex-1">
                    <p className="truncate text-sm font-medium text-slate-900">{t.description}</p>
                    <p className="text-xs text-slate-500">{formatShortDate(t.occurredOn)} · {accountName(t.accountId)}</p>
                  </div>
                  <select aria-label={`Categoria de ${t.description}`} value={t.category}
                    disabled={recategorize.isPending}
                    onChange={(e) => recategorize.mutate({ id: t.id, category: e.target.value as TransactionCategory })}
                    className={`min-h-11 max-w-40 rounded-lg bg-white px-2 text-xs ring-1 ${t.category === 'UNCATEGORIZED' ? 'ring-amber-400' : 'ring-slate-200'}`}>
                    {ALL_CATEGORIES.map((c) => <option key={c} value={c}>{CATEGORY_LABELS[c]}</option>)}
                  </select>
                  <span className={`w-28 text-right text-sm font-semibold tabular ${signOf(t.amount) < 0 ? 'text-slate-900' : 'text-emerald-700'}`}>
                    {formatBRL(t.amount)}
                  </span>
                </li>
              ))}
            </ul>
          )}
          {list.isSuccess && list.data.totalPages > 1 && (
            <nav aria-label="Paginação" className="mt-3 flex items-center justify-between">
              <Button variant="ghost" disabled={page === 0} onClick={() => setPage(page - 1)}>Anterior</Button>
              <span className="text-xs text-slate-500">Página {page + 1} de {list.data.totalPages}</span>
              <Button variant="ghost" disabled={page + 1 >= list.data.totalPages} onClick={() => setPage(page + 1)}>Próxima</Button>
            </nav>
          )}
        </div>
      </Card>

      {modal === 'entry' && accounts.data && (
        <Modal title="Lançar gasto ou entrada" onClose={() => setModal(null)}>
          <QuickEntryForm accounts={accounts.data} onDone={() => { setModal(null); setFeedback('Lançamento salvo.'); }} />
        </Modal>
      )}
      {modal === 'import' && accounts.data && (
        <Modal title="Importar extrato" onClose={() => setModal(null)}>
          <ImportForm accounts={accounts.data} />
        </Modal>
      )}
    </div>
  );
}
