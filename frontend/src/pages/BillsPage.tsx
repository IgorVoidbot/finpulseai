import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { CalendarCheck, Pencil, Plus, Trash2 } from 'lucide-react';
import { useCallback, useState } from 'react';
import { ApiError } from '../api/client';
import { billsApi, cashflowApi } from '../api/endpoints';
import type { Bill, BillRequest } from '../api/types';
import { BillForm } from '../components/BillForm';
import { Alert } from '../components/ui/Alert';
import { Badge, type BadgeTone } from '../components/ui/Badge';
import { Button } from '../components/ui/Button';
import { Card } from '../components/ui/Card';
import { Modal } from '../components/ui/Modal';
import { ErrorState, LoadingCard } from '../components/ui/States';
import { Toast } from '../components/ui/Toast';
import { type BillStatus, billCycleStatus } from '../lib/billStatus';
import { formatBRL, formatShortDate } from '../lib/format';
import { plural } from '../lib/plural';

const BILL_STATUS: Record<BillStatus, { label: string; tone: BadgeTone; one: string; many: string }> = {
  PAID: { label: 'Paga', tone: 'emerald', one: 'paga', many: 'pagas' },
  PENDING: { label: 'Pendente', tone: 'amber', one: 'pendente', many: 'pendentes' },
  OVERDUE: { label: 'Vencida', tone: 'rose', one: 'vencida', many: 'vencidas' },
  NEXT_CYCLE: { label: 'Próximo ciclo', tone: 'slate', one: 'no próximo ciclo', many: 'no próximo ciclo' },
  ON_CARD: { label: 'No cartão', tone: 'indigo', one: 'no cartão', many: 'no cartão' },
  INACTIVE: { label: 'Inativa', tone: 'slate', one: 'inativa', many: 'inativas' },
};

const ORDER: BillStatus[] = ['OVERDUE', 'PENDING', 'PAID', 'NEXT_CYCLE', 'ON_CARD', 'INACTIVE'];

type Editing = { mode: 'create' } | { mode: 'edit'; bill: Bill } | null;

export function BillsPage() {
  const queryClient = useQueryClient();
  const bills = useQuery({ queryKey: ['bills'], queryFn: billsApi.list });
  const cycle = useQuery({ queryKey: ['safe-balance'], queryFn: cashflowApi.safeBalance });
  const [editing, setEditing] = useState<Editing>(null);
  const [deleting, setDeleting] = useState<Bill | null>(null);
  const [toast, setToast] = useState<string | null>(null);
  const dismiss = useCallback(() => setToast(null), []);

  // Conta fixa muda o Saldo Livre e, por consequência, o plano de hoje.
  const refresh = () => Promise.all([
    queryClient.invalidateQueries({ queryKey: ['bills'] }),
    queryClient.invalidateQueries({ queryKey: ['safe-balance'] }),
    queryClient.invalidateQueries({ queryKey: ['plan'] }),
  ]);

  const save = useMutation({
    mutationFn: (body: BillRequest) => (editing?.mode === 'edit' ? billsApi.update(editing.bill.id, body) : billsApi.create(body)),
    onSuccess: async () => {
      setToast(editing?.mode === 'edit' ? 'Conta fixa atualizada.' : 'Conta fixa adicionada.');
      setEditing(null);
      await refresh();
    },
  });
  const remove = useMutation({
    mutationFn: (id: string) => billsApi.remove(id),
    onSuccess: async () => {
      setToast('Conta fixa excluída.');
      setDeleting(null);
      await refresh();
    },
  });

  const openForm = (next: Editing) => { save.reset(); setEditing(next); };
  const statusOf = (b: Bill) => (cycle.data ? billCycleStatus(b, cycle.data) : null);
  const sorted = [...(bills.data ?? [])].sort((a, b) => {
    const sa = statusOf(a)?.status;
    const sb = statusOf(b)?.status;
    return (sa && sb ? ORDER.indexOf(sa) - ORDER.indexOf(sb) : 0) || a.dueDay - b.dueDay;
  });
  const counts = sorted.reduce<Partial<Record<BillStatus, number>>>((acc, b) => {
    const s = statusOf(b)?.status;
    if (s) acc[s] = (acc[s] ?? 0) + 1;
    return acc;
  }, {});

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-end justify-between gap-3">
        <div>
          <h1 className="text-2xl font-bold tracking-tight text-slate-50">Contas fixas</h1>
          <p className="text-sm text-slate-400">
            Aluguel, internet, escola… As pendentes até o salário saem do seu Saldo Livre.
          </p>
        </div>
        <Button onClick={() => openForm({ mode: 'create' })}><Plus className="size-4" aria-hidden /> Nova conta fixa</Button>
      </div>

      {cycle.data && (
        <p className="text-xs text-slate-400">
          Ciclo atual: {formatShortDate(cycle.data.cycleStart)} a {formatShortDate(cycle.data.nextPayday)} (próximo salário).
        </p>
      )}
      {cycle.isError && (
        <Alert tone="warning" title="Status indisponível">Não conseguimos calcular o ciclo agora; os status aparecem quando o Saldo Livre carregar.</Alert>
      )}

      {Object.keys(counts).length > 0 && (
        <ul className="flex flex-wrap gap-2" aria-label="Resumo por status">
          {ORDER.filter((s) => counts[s]).map((s) => (
            <li key={s}><Badge tone={BILL_STATUS[s].tone}>{plural(counts[s] ?? 0, BILL_STATUS[s].one, BILL_STATUS[s].many)}</Badge></li>
          ))}
        </ul>
      )}

      {bills.isPending && <LoadingCard label="Carregando contas fixas" />}
      {bills.isError && <ErrorState message={bills.error.message} onRetry={() => void bills.refetch()} />}
      {bills.isSuccess && sorted.length === 0 && (
        <Card className="text-center">
          <CalendarCheck className="mx-auto size-8 text-emerald-300" aria-hidden />
          <p className="mt-3 text-sm text-slate-300">Nenhuma conta fixa cadastrada.</p>
          <p className="mt-1 text-xs text-slate-400">Cadastre as contas do mês para o Saldo Livre reservar o dinheiro delas.</p>
        </Card>
      )}
      {bills.isSuccess && sorted.length > 0 && (
        <Card>
          <ul className="divide-y divide-white/[0.06]" aria-label="Lista de contas fixas">
            {sorted.map((b) => {
              const st = statusOf(b);
              return (
                <li key={b.id} className="flex flex-wrap items-center gap-3 py-3" data-testid={`bill-${b.id}`}>
                  <div className="min-w-0 flex-1">
                    <p className={`flex flex-wrap items-center gap-2 text-sm font-medium ${b.active ? 'text-slate-100' : 'text-slate-400'}`}>
                      {b.name}
                      {st && <Badge tone={BILL_STATUS[st.status].tone}>{BILL_STATUS[st.status].label}</Badge>}
                    </p>
                    <p className="text-xs text-slate-400">
                      Todo dia {b.dueDay}
                      {st?.dueDate && <> · neste ciclo, {formatShortDate(st.dueDate)}</>}
                      {b.paymentMethod === 'CREDIT_CARD' && ' · entra na fatura do cartão'}
                    </p>
                  </div>
                  <span className="text-sm font-semibold text-slate-100 tabular">{formatBRL(b.amount)}</span>
                  <div className="flex">
                    <button type="button" aria-label={`Editar ${b.name}`} onClick={() => openForm({ mode: 'edit', bill: b })}
                      className="inline-flex size-11 items-center justify-center rounded-lg text-slate-400 hover:bg-white/[0.06] hover:text-slate-100">
                      <Pencil className="size-4" aria-hidden />
                    </button>
                    <button type="button" aria-label={`Excluir ${b.name}`} onClick={() => { remove.reset(); setDeleting(b); }}
                      className="inline-flex size-11 items-center justify-center rounded-lg text-slate-400 hover:bg-rose-500/10 hover:text-rose-200">
                      <Trash2 className="size-4" aria-hidden />
                    </button>
                  </div>
                </li>
              );
            })}
          </ul>
        </Card>
      )}

      {editing && (
        <Modal title={editing.mode === 'edit' ? 'Editar conta fixa' : 'Nova conta fixa'} onClose={() => setEditing(null)}>
          <BillForm bill={editing.mode === 'edit' ? editing.bill : undefined} saving={save.isPending} error={save.error}
            onSubmit={(body) => save.mutate(body)} />
        </Modal>
      )}
      {deleting && (
        <Modal title="Excluir conta fixa" onClose={() => setDeleting(null)}>
          <p className="text-sm text-slate-300">
            Excluir <strong className="text-slate-50">{deleting.name}</strong>? Ela deixa de ser descontada do Saldo Livre.
          </p>
          {remove.isError && (
            <div className="mt-3"><Alert tone="danger">{remove.error instanceof ApiError ? remove.error.message : 'Não foi possível excluir.'}</Alert></div>
          )}
          <div className="mt-5 flex gap-2">
            <Button variant="secondary" onClick={() => setDeleting(null)}>Cancelar</Button>
            <Button variant="danger" block loading={remove.isPending} onClick={() => remove.mutate(deleting.id)}>
              <Trash2 className="size-4" aria-hidden /> Excluir
            </Button>
          </div>
        </Modal>
      )}
      <Toast message={toast} onDismiss={dismiss} />
    </div>
  );
}
