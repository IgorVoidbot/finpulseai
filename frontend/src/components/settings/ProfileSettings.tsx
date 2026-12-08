import { useMutation, useQueryClient } from '@tanstack/react-query';
import { UserRound } from 'lucide-react';
import { type FormEvent, useState } from 'react';
import { ApiError } from '../../api/client';
import { profileApi } from '../../api/endpoints';
import type { Profile } from '../../api/types';
import { parseMoneyInput, toMoneyInputText } from '../../lib/moneyInput';
import { Alert } from '../ui/Alert';
import { Button } from '../ui/Button';
import { Card } from '../ui/Card';
import { MoneyField } from '../ui/MoneyField';
import { TextField } from '../ui/TextField';

/** Fração do backend ("0.50000000") → percentual inteiro para o campo (só posiciona o texto, não é dinheiro). */
function toPercentText(fraction: string): string {
  return String(Math.round(Number(fraction) * 100));
}

/** Percentual inteiro (0 a 100) → fração decimal em texto, sem ponto flutuante: 5 → "0.05", 100 → "1.00". */
function percentToFraction(p: number): string {
  return p === 100 ? '1.00' : `0.${String(p).padStart(2, '0')}`;
}

function parseIntIn(text: string, min: number, max: number): number | null {
  if (!/^\d{1,3}$/.test(text.trim())) return null;
  const n = Number(text.trim());
  return n >= min && n <= max ? n : null;
}

const optionalMoney = (t: string) => (t.trim() ? parseMoneyInput(t) : null);
const moneyText = (v: string | null) => (v ? toMoneyInputText(v) : '');

/** Perfil completo (PUT /profile é uma atualização total: campos não exibidos são reenviados como estão). */
export function ProfileSettings({ profile, onSaved }: { profile: Profile; onSaved: (msg: string) => void }) {
  const queryClient = useQueryClient();
  const [salary, setSalary] = useState(moneyText(profile.netSalary));
  const [payday, setPayday] = useState(profile.payday ? String(profile.payday) : '');
  const [groceries, setGroceries] = useState(moneyText(profile.estimateGroceriesMonthly));
  const [meals, setMeals] = useState(moneyText(profile.estimateMealsMonthly));
  const [transport, setTransport] = useState(moneyText(profile.estimateTransportMonthly));
  const [health, setHealth] = useState(moneyText(profile.estimateHealthMonthly));
  const [reserveMonths, setReserveMonths] = useState(String(profile.reserveMonths));
  const [fixedIncome, setFixedIncome] = useState(toPercentText(profile.targetFixedIncome));
  const [equity, setEquity] = useState(toPercentText(profile.targetEquity));
  const [reits, setReits] = useState(toPercentText(profile.targetReits));
  const [errors, setErrors] = useState<Record<string, string>>({});

  const save = useMutation({
    mutationFn: profileApi.update,
    onSuccess: async (updated) => {
      queryClient.setQueryData(['profile'], updated);
      await Promise.all([
        queryClient.invalidateQueries({ queryKey: ['safe-balance'] }),
        queryClient.invalidateQueries({ queryKey: ['plan'] }),
      ]);
      onSaved('Perfil salvo. Saldo Livre e plano recalculados.');
    },
    onError: (err) => { if (err instanceof ApiError) setErrors(err.fieldErrors); },
  });

  function submit(e: FormEvent) {
    e.preventDefault();
    const found: Record<string, string> = {};
    const net = parseMoneyInput(salary);
    if (!net || net === '0.00') found.netSalary = 'Informe seu salário líquido.';
    const day = parseIntIn(payday, 1, 31);
    if (day === null) found.payday = 'Dia entre 1 e 31.';
    const estimates = { groceries, meals, transport, health };
    for (const [k, v] of Object.entries(estimates)) if (v.trim() && parseMoneyInput(v) === null) found[k] = 'Valor inválido.';
    const months = parseIntIn(reserveMonths, 3, 12);
    if (months === null) found.reserveMonths = 'Entre 3 e 12 meses.';
    const fi = parseIntIn(fixedIncome, 0, 100);
    const eq = parseIntIn(equity, 0, 100);
    const re = parseIntIn(reits, 0, 100);
    if (fi === null || eq === null || re === null || fi + eq + re !== 100) found.target = 'Os três percentuais devem somar 100%.';
    setErrors(found);
    if (Object.keys(found).length > 0 || !net || day === null || months === null || fi === null || eq === null || re === null) return;
    save.mutate({
      netSalary: net, payday: day,
      estimateGroceriesMonthly: optionalMoney(groceries), estimateMealsMonthly: optionalMoney(meals),
      estimateTransportMonthly: optionalMoney(transport), estimateHealthMonthly: optionalMoney(health),
      reserveMonths: months,
      safetyFloor: profile.safetyFloor, safetyPercent: profile.safetyPercent, minContribution: profile.minContribution,
      targetFixedIncome: percentToFraction(fi), targetEquity: percentToFraction(eq), targetReits: percentToFraction(re),
    });
  }

  return (
    <Card title={<span className="flex items-center gap-2"><UserRound className="size-5 text-emerald-300" aria-hidden /> Perfil</span>}>
      <form onSubmit={submit} noValidate className="space-y-5">
        {save.isError && !Object.keys(errors).length && (
          <Alert tone="danger">{save.error instanceof ApiError ? save.error.message : 'Não foi possível salvar.'}</Alert>
        )}
        <div className="grid gap-4 sm:grid-cols-2">
          <MoneyField label="Salário líquido mensal" value={salary} onChange={setSalary} error={errors.netSalary}
            hint="O valor que cai na sua conta no mês. Se recebe vale (adiantamento), some o vale e o restante." />
          <TextField label="Dia do pagamento" inputMode="numeric" value={payday} onChange={(e) => setPayday(e.target.value)}
            error={errors.payday} hint="Se recebe vale (adiantamento), informe o dia do pagamento principal, o do restante do salário. Se cair em fim de semana ou feriado, antecipamos." />
        </div>
        <fieldset>
          <legend className="text-sm font-semibold text-slate-200">Estimativas de gastos essenciais (por mês)</legend>
          <p className="mt-0.5 text-xs text-slate-400">Usadas no início e como piso: se o histórico mostrar menos, vale a estimativa. Deixe em branco para não usar.</p>
          <div className="mt-3 grid gap-4 sm:grid-cols-2">
            <MoneyField label="Mercado" value={groceries} onChange={setGroceries} error={errors.groceries} />
            <MoneyField label="Refeições fora / delivery" value={meals} onChange={setMeals} error={errors.meals} />
            <MoneyField label="Transporte" value={transport} onChange={setTransport} error={errors.transport} />
            <MoneyField label="Saúde e farmácia" value={health} onChange={setHealth} error={errors.health} />
          </div>
        </fieldset>
        <TextField label="Reserva de emergência (meses de gastos essenciais)" inputMode="numeric" value={reserveMonths}
          onChange={(e) => setReserveMonths(e.target.value)} error={errors.reserveMonths} className="sm:max-w-xs" />
        <fieldset>
          <legend className="text-sm font-semibold text-slate-200">Alocação-alvo (depois da reserva)</legend>
          <div className="mt-3 grid grid-cols-3 gap-3">
            <TextField label="Renda fixa %" inputMode="numeric" value={fixedIncome} onChange={(e) => setFixedIncome(e.target.value)} />
            <TextField label="Ações %" inputMode="numeric" value={equity} onChange={(e) => setEquity(e.target.value)} />
            <TextField label="FIIs %" inputMode="numeric" value={reits} onChange={(e) => setReits(e.target.value)} />
          </div>
          {(errors.target ?? errors.targetFixedIncome) && (
            <p className="mt-1 text-sm text-rose-300">{errors.target ?? errors.targetFixedIncome}</p>
          )}
        </fieldset>
        <Button type="submit" loading={save.isPending}>Salvar perfil</Button>
      </form>
    </Card>
  );
}
