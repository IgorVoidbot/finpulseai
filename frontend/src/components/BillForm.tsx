import { type FormEvent, useState } from 'react';
import { ApiError } from '../api/client';
import type { Bill, BillRequest, PaymentMethod } from '../api/types';
import { parseMoneyInput, toMoneyInputText } from '../lib/moneyInput';
import { Alert } from './ui/Alert';
import { Button } from './ui/Button';
import { MoneyField } from './ui/MoneyField';
import { SelectField } from './ui/SelectField';
import { TextField } from './ui/TextField';

export function BillForm({ bill, onSubmit, saving, error }: { bill?: Bill; onSubmit: (body: BillRequest) => void;
  saving: boolean; error: unknown }) {
  const [name, setName] = useState(bill?.name ?? '');
  const [amount, setAmount] = useState(bill ? toMoneyInputText(bill.amount) : '');
  const [dueDay, setDueDay] = useState(bill ? String(bill.dueDay) : '');
  const [paymentMethod, setPaymentMethod] = useState<PaymentMethod>(bill?.paymentMethod ?? 'ACCOUNT');
  const [matchKeyword, setMatchKeyword] = useState(bill?.matchKeyword ?? '');
  const [active, setActive] = useState(bill?.active ?? true);
  const [errors, setErrors] = useState<Record<string, string>>({});

  const serverErrors = error instanceof ApiError ? error.fieldErrors : {};
  const shown = { ...serverErrors, ...errors };

  function submit(e: FormEvent) {
    e.preventDefault();
    const value = parseMoneyInput(amount);
    const day = /^\d{1,2}$/.test(dueDay.trim()) ? Number(dueDay.trim()) : NaN;
    const keyword = matchKeyword.trim();
    const found: Record<string, string> = {};
    if (!name.trim()) found.name = 'Dê um nome (ex.: Aluguel, Internet).';
    if (!value || value === '0.00') found.amount = 'Informe um valor maior que zero.';
    if (!(day >= 1 && day <= 31)) found.dueDay = 'Dia entre 1 e 31.';
    if (keyword && (keyword.length < 3 || keyword.length > 100)) found.matchKeyword = 'Use de 3 a 100 caracteres.';
    setErrors(found);
    if (Object.keys(found).length > 0 || !value) return;
    onSubmit({ name: name.trim(), amount: value, dueDay: day, paymentMethod, matchKeyword: keyword || null, active });
  }

  return (
    <form onSubmit={submit} noValidate className="space-y-4">
      {error instanceof ApiError && Object.keys(error.fieldErrors).length === 0 && <Alert tone="danger">{error.message}</Alert>}
      {error !== null && error !== undefined && !(error instanceof ApiError) && <Alert tone="danger">Não foi possível salvar.</Alert>}
      <TextField label="Nome" value={name} maxLength={80} onChange={(e) => setName(e.target.value)} error={shown.name}
        placeholder="Ex.: Aluguel" />
      <div className="grid grid-cols-2 gap-3">
        <MoneyField label="Valor" value={amount} onChange={setAmount} error={shown.amount} />
        <TextField label="Dia do vencimento" inputMode="numeric" value={dueDay} onChange={(e) => setDueDay(e.target.value)}
          error={shown.dueDay} />
      </div>
      <SelectField label="Como você paga" value={paymentMethod} onChange={(e) => setPaymentMethod(e.target.value as PaymentMethod)}
        options={[{ value: 'ACCOUNT', label: 'Débito/boleto na conta' }, { value: 'CREDIT_CARD', label: 'No cartão de crédito' }]} />
      <TextField label="Palavra no extrato (opcional)" value={matchKeyword} onChange={(e) => setMatchKeyword(e.target.value)}
        error={shown.matchKeyword} hint="Ajuda a reconhecer o pagamento no extrato (ex.: ENEL)." />
      {bill && (
        <label className="flex min-h-11 items-center gap-3 text-sm font-medium text-slate-300">
          <input type="checkbox" className="size-5 accent-emerald-500" checked={active} onChange={(e) => setActive(e.target.checked)} />
          Conta ativa
        </label>
      )}
      <Button type="submit" block loading={saving}>{bill ? 'Salvar alterações' : 'Adicionar conta fixa'}</Button>
    </form>
  );
}
