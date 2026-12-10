import { useQuery, useQueryClient } from '@tanstack/react-query';
import { ArrowLeft, ArrowRight, Check } from 'lucide-react';
import { type FormEvent, useRef, useState } from 'react';
import { useNavigate } from 'react-router';
import { ApiError } from '../api/client';
import { accountsApi, profileApi } from '../api/endpoints';
import { AuthLayout } from '../components/AuthLayout';
import { Alert } from '../components/ui/Alert';
import { Button } from '../components/ui/Button';
import { MoneyField } from '../components/ui/MoneyField';
import { TextField } from '../components/ui/TextField';
import { formatBRL } from '../lib/format';
import { parseMoneyInput } from '../lib/moneyInput';
import type { Account } from '../api/types';

type Errors = Record<string, string>;

/**
 * Corrente vista quando a pessoa chegou ao passo do saldo (R-33). A confirmação usa a versão desse momento, nunca uma
 * relida depois, para não sobrescrever um lançamento feito em outra aba nesse meio-tempo. Uma versão mais antiga só
 * pode gerar 409 (lado seguro). `null` = não havia corrente; `'unknown'` = a lista ainda não tinha chegado;
 * `'unset'` = ainda não congelada.
 */
type Declared = { id: string; version: number } | null | 'unknown' | 'unset';

/** O que esta sessão já gravou na corrente: numa nova tentativa, só regrava se o saldo informado mudou. */
type SavedChecking = { id: string; balance: string; version: number };

type ChangeReason = 'changed' | 'found' | 'gone';

/** A corrente não está como a pessoa a viu: ela precisa conferir o saldo de novo antes de gravar. */
class CheckingChanged extends Error {
  readonly current: Account | null;
  readonly reason: ChangeReason;
  constructor(current: Account | null, reason: ChangeReason) {
    super('a conta corrente mudou');
    this.current = current;
    this.reason = reason;
  }
}

function changeMessage(err: CheckingChanged): string {
  const balance = err.current ? formatBRL(err.current.balance) : '';
  switch (err.reason) {
    case 'changed':
      return `O saldo da conta corrente mudou enquanto você preenchia (outro lançamento foi registrado): agora está em ${balance}. Confira o saldo atual e continue.`;
    case 'found':
      return `Encontramos uma conta corrente com saldo de ${balance}. Confira o saldo atual e continue.`;
    default:
      return 'A conta corrente não foi encontrada. Confira o saldo atual e continue.';
  }
}

const STEPS = ['Seu salário', 'Suas contas', 'Seus gastos'] as const;

/** Inteiro de 1 a 31 a partir do texto digitado (dia do mês; não é valor monetário). */
function parseDay(text: string): number | null {
  if (!/^\d{1,2}$/.test(text.trim())) return null;
  const day = Number(text.trim());
  return day >= 1 && day <= 31 ? day : null;
}

/**
 * Onboarding em 3 passos (S4-02). Não exige CSV/OFX: com salário, saldo e estimativas o Saldo Livre já pode ser
 * calculado. Nada é gravado até o último passo, então voltar e corrigir é seguro.
 */
export function OnboardingPage() {
  const navigate = useNavigate();
  const queryClient = useQueryClient();
  const [step, setStep] = useState(0);
  const [errors, setErrors] = useState<Errors>({});
  const [submitError, setSubmitError] = useState<string | null>(null);
  const [saving, setSaving] = useState(false);
  // Trava síncrona contra clique duplo: o estado `saving` só desabilita o botão na próxima renderização.
  const submitting = useRef(false);
  // Contas lidas ao abrir a página. A versão da corrente é congelada uma única vez, ao entrar no passo do saldo, e
  // só é reaberta depois de um conflito mostrado à pessoa: revalidações do cache não a mudam.
  const accounts = useQuery({ queryKey: ['accounts'], queryFn: accountsApi.list });
  const declared = useRef<Declared>('unset');
  const saved = useRef<SavedChecking | null>(null);

  const [salary, setSalary] = useState('');
  const [payday, setPayday] = useState('');
  const [checking, setChecking] = useState('');
  const [reserve, setReserve] = useState('');
  const [hasCard, setHasCard] = useState(false);
  const [cardName, setCardName] = useState('Cartão de crédito');
  const [closingDay, setClosingDay] = useState('');
  const [dueDay, setDueDay] = useState('');
  const [groceries, setGroceries] = useState('');
  const [meals, setMeals] = useState('');
  const [transport, setTransport] = useState('');
  const [health, setHealth] = useState('');

  function validate(s: number): Errors {
    const e: Errors = {};
    if (s === 0) {
      const v = parseMoneyInput(salary);
      if (!v || v === '0.00') e.salary = 'Informe seu salário líquido (ex.: 3.500,00).';
      if (parseDay(payday) === null) e.payday = 'Informe um dia entre 1 e 31.';
    }
    if (s === 1) {
      if (parseMoneyInput(checking, { allowNegative: true }) === null) e.checking = 'Informe o saldo atual (pode ser 0).';
      if (reserve.trim() && parseMoneyInput(reserve) === null) e.reserve = 'Valor inválido.';
      if (hasCard) {
        if (!cardName.trim()) e.cardName = 'Dê um nome ao cartão.';
        if (parseDay(closingDay) === null) e.closingDay = 'Dia entre 1 e 31.';
        if (parseDay(dueDay) === null) e.dueDay = 'Dia entre 1 e 31.';
      }
    }
    if (s === 2) {
      for (const [key, text] of Object.entries({ groceries, meals, transport, health })) {
        if (text.trim() && parseMoneyInput(text) === null) e[key] = 'Valor inválido.';
      }
    }
    return e;
  }

  function next(e: FormEvent) {
    e.preventDefault();
    const found = validate(step);
    setErrors(found);
    if (Object.keys(found).length > 0) return;
    if (step === 0 && declared.current === 'unset') {
      const current = accounts.data?.find((a) => a.type === 'CHECKING');
      declared.current = accounts.data ? (current ? { id: current.id, version: current.version } : null) : 'unknown';
    }
    if (step < STEPS.length - 1) {
      setStep(step + 1);
    } else {
      void submit();
    }
  }

  const optionalMoney = (t: string) => (t.trim() ? parseMoneyInput(t) : null);
  // Vazio = não informado (o Saldo Livre fica indeterminado até a pessoa informar no Início); 0 = não gasta com isso.
  const allEstimatesFilled = [groceries, meals, transport, health].every((t) => t.trim() !== '');

  /** Confirma o saldo com a versão dada; conflito ou conta apagada viram CheckingChanged. */
  async function confirmChecking(id: string, version: number, balance: string): Promise<Account> {
    try {
      return await accountsApi.confirmBalance(id, { balance, expectedVersion: version });
    } catch (err) {
      if (err instanceof ApiError && (err.status === 409 || err.status === 404)) {
        const now = (await accountsApi.list()).find((a) => a.id === id) ?? null;
        throw new CheckingChanged(now, now ? 'changed' : 'gone');
      }
      throw err;
    }
  }

  /**
   * Grava o saldo da corrente sem sobrescrever lançamentos de outra aba (R-33): usa a versão vista no passo do saldo
   * ou, numa nova tentativa, a devolvida pela gravação anterior desta sessão.
   */
  async function saveChecking(existing: Account[]) {
    const balance = parseMoneyInput(checking, { allowNegative: true }) as string;
    const done = saved.current;
    let result: Account;
    if (done) {
      if (done.balance === balance) return;
      result = await confirmChecking(done.id, done.version, balance);
    } else if (declared.current && typeof declared.current === 'object') {
      result = await confirmChecking(declared.current.id, declared.current.version, balance);
    } else {
      const current = existing.find((a) => a.type === 'CHECKING');
      // Não havia corrente (ou não se sabia) quando a pessoa chegou ao passo do saldo, e agora há.
      if (current) throw new CheckingChanged(current, 'found');
      result = await accountsApi.create({ name: 'Conta corrente', type: 'CHECKING', balance });
    }
    saved.current = { id: result.id, balance: result.balance, version: result.version };
  }

  async function submit() {
    if (submitting.current) return;
    submitting.current = true;
    setSaving(true);
    setSubmitError(null);
    try {
      const existing = await accountsApi.list();
      const profile = await profileApi.update({
        netSalary: parseMoneyInput(salary) as string,
        payday: parseDay(payday) as number,
        estimateGroceriesMonthly: optionalMoney(groceries),
        estimateMealsMonthly: optionalMoney(meals),
        estimateTransportMonthly: optionalMoney(transport),
        estimateHealthMonthly: optionalMoney(health),
      });
      // Idempotente: se a pessoa já tinha contas (repetiu o onboarding ou um envio anterior falhou no meio),
      // não duplica.
      await saveChecking(existing);
      const reserveValue = optionalMoney(reserve);
      if (reserveValue && reserveValue !== '0.00' && !existing.some((a) => a.type === 'RESERVE')) {
        await accountsApi.create({ name: 'Reserva de emergência', type: 'RESERVE', balance: reserveValue });
      }
      if (hasCard && !existing.some((a) => a.type === 'CREDIT_CARD' && a.name === cardName.trim())) {
        await accountsApi.create({ name: cardName.trim(), type: 'CREDIT_CARD',
          closingDay: parseDay(closingDay) as number, dueDay: parseDay(dueDay) as number });
      }
      if (!profile.onboardingComplete) {
        throw new Error('perfil ainda incompleto');
      }
      // Antes de navegar, o cache já precisa refletir o servidor. invalidateQueries() não basta: ele só refaz
      // queries ativas, e a do perfil não está ativa aqui. O guarda do Início leria o perfil antigo
      // (onboardingComplete=false) e devolveria a pessoa para cá.
      queryClient.setQueryData(['profile'], profile);
      queryClient.setQueryData(['accounts'], await accountsApi.list());
      // Saldo Livre, plano e afins foram calculados sem perfil/contas: descarta para o Início buscar do zero.
      for (const key of ['safe-balance', 'plan', 'simulation', 'transactions', 'bills']) {
        queryClient.removeQueries({ queryKey: [key] });
      }
      navigate('/', { replace: true });
    } catch (err) {
      if (err instanceof CheckingChanged) {
        // Volta ao passo do saldo. A versão mostrada na mensagem passa a ser a vista: a próxima gravação a usa, e um
        // novo lançamento até lá gera outro conflito.
        const current = err.current;
        declared.current = current ? { id: current.id, version: current.version } : null;
        saved.current = null;
        setStep(1);
        setSubmitError(changeMessage(err));
      } else {
        setSubmitError(err instanceof ApiError ? err.message : 'Não foi possível salvar. Tente novamente.');
      }
      submitting.current = false;
      setSaving(false);
    }
  }

  return (
    <AuthLayout wide>
      <h1 className="text-2xl font-bold tracking-tight text-slate-50">Vamos calcular seu Saldo Livre</h1>
      <p className="mt-2 text-sm leading-relaxed text-slate-300">
        3 passos rápidos para descobrir quanto você pode investir hoje sem comprometer suas contas. Extratos podem vir depois.
      </p>

      <ol className="mt-6 grid grid-cols-3 gap-2" aria-label="Progresso">
        {STEPS.map((label, i) => (
          <li key={label} aria-current={i === step ? 'step' : undefined}>
            <div className={`h-1.5 rounded-full transition-colors ${i <= step ? 'bg-gradient-to-r from-emerald-400 to-cyan-400' : 'bg-white/10'}`} />
            <span className={`mt-1 block text-xs ${i === step ? 'font-semibold text-slate-100' : 'text-slate-400'}`}>
              {label}
            </span>
          </li>
        ))}
      </ol>
      <p className="sr-only" aria-live="polite">Passo {step + 1} de 3: {STEPS[step]}</p>

      <form onSubmit={next} noValidate className="mt-6 space-y-4">
        {submitError && <Alert tone="danger">{submitError}</Alert>}

        {step === 0 && (
          <>
            <MoneyField label="Salário líquido mensal" value={salary} onChange={setSalary} error={errors.salary}
              hint="O valor que cai na sua conta no mês. Se recebe vale (adiantamento), some o vale e o restante." autoFocus />
            <TextField label="Dia do pagamento" inputMode="numeric" value={payday} error={errors.payday}
              onChange={(e) => setPayday(e.target.value)} hint="Se recebe vale (adiantamento), informe o dia do pagamento principal, o do restante do salário. Se cair em fim de semana ou feriado, antecipamos." />
          </>
        )}

        {step === 1 && (
          <>
            <MoneyField label="Saldo atual da conta corrente" value={checking} onChange={setChecking}
              error={errors.checking} hint="Pode ser negativo se estiver no cheque especial." autoFocus />
            <MoneyField label="Reserva de emergência (opcional)" value={reserve} onChange={setReserve}
              error={errors.reserve} hint="Dinheiro guardado com liquidez diária. Nunca entra no Saldo Livre." />
            <label className="flex min-h-11 items-center gap-3 text-sm font-medium text-slate-300">
              <input type="checkbox" className="size-5 accent-emerald-500" checked={hasCard}
                onChange={(e) => setHasCard(e.target.checked)} />
              Tenho cartão de crédito
            </label>
            {hasCard && (
              <div className="space-y-4 rounded-xl border border-white/[0.06] bg-white/[0.02] p-3">
                <TextField label="Nome do cartão" value={cardName} error={errors.cardName}
                  onChange={(e) => setCardName(e.target.value)} />
                <div className="grid grid-cols-2 gap-3">
                  <TextField label="Dia do fechamento" inputMode="numeric" value={closingDay}
                    error={errors.closingDay} onChange={(e) => setClosingDay(e.target.value)} />
                  <TextField label="Dia do vencimento" inputMode="numeric" value={dueDay}
                    error={errors.dueDay} onChange={(e) => setDueDay(e.target.value)} />
                </div>
              </div>
            )}
          </>
        )}

        {step === 2 && (
          <>
            <p className="text-sm text-slate-300">
              Quanto você gasta por mês com o essencial? Um valor aproximado basta; se não gasta nada com algum item, informe 0.
            </p>
            <p className="rounded-xl border border-emerald-400/20 bg-emerald-400/[0.05] p-3 text-xs leading-relaxed text-slate-300">
              Sem esses valores não dá para calcular seu Saldo Livre com segurança: mostraríamos mais do que você pode guardar.
              Pode deixar em branco e informar depois, no Início. Usamos a estimativa no começo e como piso: se o histórico mostrar
              gastos menores, vale a sua estimativa.
            </p>
            <MoneyField label="Mercado" value={groceries} onChange={setGroceries} error={errors.groceries} autoFocus />
            <MoneyField label="Refeições fora / delivery" value={meals} onChange={setMeals} error={errors.meals} />
            <MoneyField label="Transporte" value={transport} onChange={setTransport} error={errors.transport} />
            <MoneyField label="Saúde e farmácia" value={health} onChange={setHealth} error={errors.health} />
          </>
        )}

        <div className="flex gap-3 pt-2">
          {step > 0 && (
            <Button type="button" variant="secondary" onClick={() => { setErrors({}); setStep(step - 1); }}>
              <ArrowLeft className="size-4" aria-hidden /> Voltar
            </Button>
          )}
          <Button type="submit" block loading={saving}>
            {step < 2 && <>Continuar <ArrowRight className="size-4" aria-hidden /></>}
            {step === 2 && (allEstimatesFilled
              ? <>Ver meu Saldo Livre <Check className="size-4" aria-hidden /></>
              : <>Preencher depois <ArrowRight className="size-4" aria-hidden /></>)}
          </Button>
        </div>
      </form>
    </AuthLayout>
  );
}
