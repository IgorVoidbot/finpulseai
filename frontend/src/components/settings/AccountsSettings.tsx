import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { CreditCard, Landmark, Pencil, Plus, PiggyBank, TrendingUp } from 'lucide-react';
import { type FormEvent, useState } from 'react';
import { ApiError } from '../../api/client';
import { accountsApi } from '../../api/endpoints';
import type { Account, AccountType } from '../../api/types';
import { formatBRL, formatShortDate } from '../../lib/format';
import { invalidateFinancialData } from '../../lib/invalidate';
import { parseMoneyInput, toMoneyInputText } from '../../lib/moneyInput';
import { brazilDayOf } from '../../lib/today';
import { Alert } from '../ui/Alert';
import { Badge } from '../ui/Badge';
import { Button } from '../ui/Button';
import { Card } from '../ui/Card';
import { Modal } from '../ui/Modal';
import { MoneyField } from '../ui/MoneyField';
import { SelectField } from '../ui/SelectField';
import { ErrorState, LoadingCard } from '../ui/States';
import { TextField } from '../ui/TextField';

const TYPES: Record<AccountType, { label: string; Icon: typeof Landmark }> = {
  CHECKING: { label: 'Conta corrente', Icon: Landmark },
  RESERVE: { label: 'Reserva', Icon: PiggyBank },
  CREDIT_CARD: { label: 'Cartão de crédito', Icon: CreditCard },
  INVESTMENT: { label: 'Investimentos', Icon: TrendingUp },
};

function parseDay(text: string): number | null {
  if (!/^\d{1,2}$/.test(text.trim())) return null;
  const d = Number(text.trim());
  return d >= 1 && d <= 31 ? d : null;
}

function AccountForm({ account, onDone }: { account?: Account; onDone: (msg: string) => void }) {
  const queryClient = useQueryClient();
  const [name, setName] = useState(account?.name ?? '');
  const [type, setType] = useState<AccountType>(account?.type ?? 'CHECKING');
  const [balance, setBalance] = useState(account ? toMoneyInputText(account.balance) : '');
  const [closingDay, setClosingDay] = useState(account?.closingDay ? String(account.closingDay) : '');
  const [dueDay, setDueDay] = useState(account?.dueDay ? String(account.dueDay) : '');
  const [errors, setErrors] = useState<Record<string, string>>({});
  // Base da edição (S7-12): o estado da conta que o formulário conhece. Saldo e versão mudam depois de uma confirmação
  // aceita (a nova tentativa não reconfirma) e depois de um 409 (relidos do servidor); nome e ciclo ficam como o
  // formulário os mostrou, para que só o que a pessoa editou seja enviado. O campo de saldo nunca é sobrescrito pela
  // releitura: o valor digitado é o que a pessoa declarou.
  const [base, setBase] = useState(account ? { balance: account.balance, version: account.version, name: account.name,
    closingDay: account.closingDay, dueDay: account.dueDay } : null);
  const [currentBalance, setCurrentBalance] = useState<string | null>(null);
  const isCard = type === 'CREDIT_CARD';

  const save = useMutation({
    mutationFn: async ({ confirmSame }: { confirmSame: boolean }) => {
      const value = isCard && !account ? null : parseMoneyInput(balance, { allowNegative: true });
      // Já validados no submit.
      const days = isCard ? { closingDay: parseDay(closingDay) as number, dueDay: parseDay(dueDay) as number } : {};
      if (!account || !base) {
        await accountsApi.create({ name: name.trim(), type, ...(value ? { balance: value } : {}), ...days });
        return 'Conta adicionada.';
      }
      // Saldo e metadados são comandos separados (S7-12). Dinheiro comparado como string decimal canônica, nunca
      // como número. O saldo só é confirmado se mudou ou se a pessoa pediu para confirmar este valor.
      const balanceChanged = value !== null && value !== parseMoneyInput(base.balance, { allowNegative: true });
      // Só os metadados alterados vão no PUT: o que não mudou fica como está no servidor, para não desfazer uma
      // edição feita em outra aba (achado 3 da revisão do Codex, R-33).
      const metadata: { name?: string; closingDay?: number; dueDay?: number } = {};
      if (name.trim() !== base.name) metadata.name = name.trim();
      if (isCard && days.closingDay !== base.closingDay) metadata.closingDay = days.closingDay;
      if (isCard && days.dueDay !== base.dueDay) metadata.dueDay = days.dueDay;
      const metadataChanged = Object.keys(metadata).length > 0;
      const confirms = value !== null && (balanceChanged || confirmSame);
      if (!confirms && !metadataChanged) return 'Nada foi alterado.';
      if (confirms) {
        const saved = await accountsApi.confirmBalance(account.id, { balance: value, expectedVersion: base.version });
        setBase((b) => b && { ...b, balance: saved.balance, version: saved.version });
      }
      if (metadataChanged) await accountsApi.update(account.id, metadata);
      return confirmSame && !metadataChanged ? 'Saldo confirmado.' : 'Conta atualizada.';
    },
    onSuccess: async (message) => {
      await invalidateFinancialData(queryClient);
      onDone(message);
    },
    onError: async (err) => {
      if (err instanceof ApiError) setErrors(err.fieldErrors);
      if (err instanceof ApiError && err.status === 409 && account) {
        // Conflito: relê a conta para a próxima tentativa usar a versão atual e mostra o saldo registrado agora.
        const fresh = await queryClient.fetchQuery({ queryKey: ['accounts'], queryFn: accountsApi.list, staleTime: 0 });
        const current = fresh.find((a) => a.id === account.id);
        if (current) {
          // Só saldo e versão são relidos. Nome e ciclo continuam comparados com o que o formulário mostrou ao abrir:
          // trocá-los aqui faria a nova tentativa enviar, como "mudança", um valor antigo que a pessoa não editou e
          // desfazer a edição da outra aba (revisão do achado 3, R-33).
          setBase((b) => b && { ...b, balance: current.balance, version: current.version });
          setCurrentBalance(current.balance);
        }
      }
      // Qualquer erro pode ter vindo depois de uma confirmação aceita (falha parcial): recarrega o que depende do saldo.
      if (account) await invalidateFinancialData(queryClient);
    },
  });

  function submit(e: FormEvent, confirmSame = false) {
    e.preventDefault();
    const found: Record<string, string> = {};
    if (!name.trim()) found.name = 'Dê um nome à conta.';
    if (!(isCard && !account) && parseMoneyInput(balance, { allowNegative: true }) === null) found.balance = 'Informe o saldo (pode ser 0).';
    if (isCard && parseDay(closingDay) === null) found.closingDay = 'Dia entre 1 e 31.';
    if (isCard && parseDay(dueDay) === null) found.dueDay = 'Dia entre 1 e 31.';
    setErrors(found);
    if (Object.keys(found).length === 0) save.mutate({ confirmSame });
  }

  return (
    <form onSubmit={submit} noValidate className="space-y-4">
      {save.isError && !Object.keys(errors).length && (
        <Alert tone="danger">{save.error instanceof ApiError ? save.error.message : 'Não foi possível salvar.'}</Alert>
      )}
      <TextField label="Nome" value={name} onChange={(e) => setName(e.target.value)} error={errors.name} />
      {!account && (
        <SelectField label="Tipo" value={type} onChange={(e) => setType(e.target.value as AccountType)}
          options={(Object.keys(TYPES) as AccountType[]).map((t) => ({ value: t, label: TYPES[t].label }))} />
      )}
      {!(isCard && !account) && (
        <MoneyField label={isCard ? 'Saldo da fatura' : 'Saldo atual'} value={balance} onChange={setBalance} error={errors.balance}
          hint={currentBalance !== null ? `Saldo registrado agora: ${formatBRL(currentBalance)}. Confira e salve de novo.`
            : account ? 'Alterar o valor confirma o saldo real de agora.'
            : type === 'CHECKING' ? 'Pode ser negativo (cheque especial).' : undefined} />
      )}
      {isCard && (
        <div className="grid grid-cols-2 gap-3">
          <TextField label="Dia do fechamento" inputMode="numeric" value={closingDay} onChange={(e) => setClosingDay(e.target.value)}
            error={errors.closingDay} />
          <TextField label="Dia do vencimento" inputMode="numeric" value={dueDay} onChange={(e) => setDueDay(e.target.value)}
            error={errors.dueDay} />
        </div>
      )}
      <Button type="submit" block loading={save.isPending}>{account ? 'Salvar' : 'Adicionar conta'}</Button>
      {account && !isCard && (
        <Button type="button" variant="secondary" block disabled={save.isPending}
          onClick={(e) => submit(e, true)}>
          Confirmar este saldo
        </Button>
      )}
    </form>
  );
}

/** Contas e cartões (GET/POST/PUT /accounts). */
export function AccountsSettings({ onSaved }: { onSaved: (msg: string) => void }) {
  const accounts = useQuery({ queryKey: ['accounts'], queryFn: accountsApi.list });
  const [editing, setEditing] = useState<{ account?: Account } | null>(null);

  return (
    <Card title={<span className="flex items-center gap-2"><Landmark className="size-5 text-cyan-300" aria-hidden /> Contas e cartões</span>}
      action={<Button variant="secondary" onClick={() => setEditing({})}><Plus className="size-4" aria-hidden /> Nova conta</Button>}>
      {accounts.isPending && <LoadingCard label="Carregando contas" />}
      {accounts.isError && <ErrorState message={accounts.error.message} onRetry={() => void accounts.refetch()} />}
      {accounts.isSuccess && accounts.data.length === 0 && <p className="text-sm text-slate-400">Nenhuma conta cadastrada.</p>}
      {accounts.isSuccess && accounts.data.length > 0 && (
        <ul className="divide-y divide-white/[0.06]" aria-label="Lista de contas">
          {accounts.data.map((a) => {
            const { label, Icon } = TYPES[a.type];
            return (
              <li key={a.id} className="flex items-center gap-3 py-3">
                <span className="inline-flex size-9 shrink-0 items-center justify-center rounded-xl bg-white/[0.04] ring-1 ring-white/10">
                  <Icon className="size-4 text-slate-300" aria-hidden />
                </span>
                <div className="min-w-0 flex-1">
                  <p className="flex flex-wrap items-center gap-2 text-sm font-medium text-slate-100">{a.name} <Badge>{label}</Badge></p>
                  <p className="text-xs text-slate-400">
                    {a.type === 'CREDIT_CARD'
                      ? `Fecha dia ${a.closingDay ?? '—'}, vence dia ${a.dueDay ?? '—'}`
                      : `Atualizado em ${formatShortDate(brazilDayOf(a.balanceUpdatedAt))}`}
                  </p>
                </div>
                <span className="text-sm font-semibold text-slate-100 tabular">{formatBRL(a.balance)}</span>
                <button type="button" aria-label={`Editar ${a.name}`} onClick={() => setEditing({ account: a })}
                  className="inline-flex size-11 items-center justify-center rounded-lg text-slate-400 hover:bg-white/[0.06] hover:text-slate-100">
                  <Pencil className="size-4" aria-hidden />
                </button>
              </li>
            );
          })}
        </ul>
      )}
      {editing && (
        <Modal title={editing.account ? 'Editar conta' : 'Nova conta'} onClose={() => setEditing(null)}>
          <AccountForm account={editing.account} onDone={(msg) => { setEditing(null); onSaved(msg); }} />
        </Modal>
      )}
    </Card>
  );
}
