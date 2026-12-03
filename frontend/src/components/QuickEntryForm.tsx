import { useMutation, useQueryClient } from '@tanstack/react-query';
import { type FormEvent, useState } from 'react';
import { ApiError } from '../api/client';
import { transactionsApi } from '../api/endpoints';
import type { Account, TransactionCategory } from '../api/types';
import { invalidateFinancialData } from '../lib/invalidate';
import { CATEGORY_LABELS } from '../lib/labels';
import { parseMoneyInput } from '../lib/moneyInput';
import { todayInBrazil } from '../lib/today';
import { Alert } from './ui/Alert';
import { Button } from './ui/Button';
import { MoneyField } from './ui/MoneyField';
import { SelectField } from './ui/SelectField';
import { TextField } from './ui/TextField';

const CATEGORY_OPTIONS = [
  { value: '', label: 'Automática (pela descrição)' },
  ...(Object.keys(CATEGORY_LABELS) as TransactionCategory[])
    .filter((c) => c !== 'UNCATEGORIZED')
    .map((c) => ({ value: c, label: CATEGORY_LABELS[c] })),
];

/** Lançamento rápido de gasto (ou entrada) do dia. */
export function QuickEntryForm({ accounts, onDone }: { accounts: Account[]; onDone: () => void }) {
  const queryClient = useQueryClient();
  const usable = accounts.filter((a) => a.type !== 'INVESTMENT');
  const [accountId, setAccountId] = useState(usable.find((a) => a.type === 'CHECKING')?.id ?? usable[0]?.id ?? '');
  const [direction, setDirection] = useState<'EXPENSE' | 'INCOME'>('EXPENSE');
  const [amount, setAmount] = useState('');
  const [description, setDescription] = useState('');
  const [date, setDate] = useState(todayInBrazil());
  const [category, setCategory] = useState('');
  const [errors, setErrors] = useState<Record<string, string>>({});

  const save = useMutation({
    mutationFn: (body: Parameters<typeof transactionsApi.create>[0]) => transactionsApi.create(body),
    onSuccess: async () => {
      await invalidateFinancialData(queryClient);
      onDone();
    },
    onError: (err) => { if (err instanceof ApiError) setErrors(err.fieldErrors); },
  });

  function submit(e: FormEvent) {
    e.preventDefault();
    const value = parseMoneyInput(amount);
    const found: Record<string, string> = {};
    if (!value || value === '0.00') found.amount = 'Informe um valor maior que zero.';
    if (!description.trim()) found.description = 'Descreva o gasto (ex.: Padaria).';
    if (!accountId) found.accountId = 'Cadastre uma conta primeiro.';
    setErrors(found);
    if (Object.keys(found).length > 0 || !value) return;
    save.mutate({ accountId, occurredOn: date, amount: value, direction, description: description.trim(),
      ...(category ? { category: category as TransactionCategory } : {}) });
  }

  return (
    <form onSubmit={submit} noValidate className="space-y-4">
      {save.isError && !Object.keys(errors).length && (
        <Alert tone="danger">{save.error instanceof ApiError ? save.error.message : 'Não foi possível salvar.'}</Alert>
      )}
      <div role="radiogroup" aria-label="Tipo" className="grid grid-cols-2 gap-1 rounded-xl border border-white/10 bg-white/[0.03] p-1">
        {(['EXPENSE', 'INCOME'] as const).map((d) => (
          <button key={d} type="button" role="radio" aria-checked={direction === d} onClick={() => setDirection(d)}
            className={`min-h-11 rounded-lg text-sm font-semibold transition-colors ${direction === d
              ? 'bg-emerald-400/15 text-emerald-100 ring-1 ring-emerald-400/30' : 'text-slate-400 hover:text-slate-200'}`}>
            {d === 'EXPENSE' ? 'Gasto' : 'Entrada'}
          </button>
        ))}
      </div>
      <MoneyField label="Valor" value={amount} onChange={setAmount} error={errors.amount} />
      <TextField label="Descrição" value={description} onChange={(e) => setDescription(e.target.value)}
        error={errors.description} placeholder="Ex.: Padaria, Uber, Farmácia" />
      <div className="grid grid-cols-2 gap-3">
        <TextField label="Data" type="date" value={date} max={todayInBrazil()} onChange={(e) => setDate(e.target.value)}
          error={errors.occurredOn} />
        <SelectField label="Conta" value={accountId} onChange={(e) => setAccountId(e.target.value)} error={errors.accountId}
          options={usable.map((a) => ({ value: a.id, label: a.name }))} />
      </div>
      <SelectField label="Categoria" value={category} onChange={(e) => setCategory(e.target.value)} options={CATEGORY_OPTIONS} />
      <Button type="submit" block loading={save.isPending}>Salvar</Button>
    </form>
  );
}
