import { ChevronRight, ShieldCheck, Sparkles } from 'lucide-react';
import type { ReactNode } from 'react';
import type { SafeBalanceBreakdown } from '../api/types';
import { type DecimalString, formatBRL, formatDate, formatShortDate, signOf } from '../lib/format';
import { BASIS_LABELS, CATEGORY_LABELS } from '../lib/labels';
import { plural } from '../lib/plural';
import { MissingEssentialsForm } from './MissingEssentialsForm';
import { WarningList } from './WarningList';
import { Badge } from './ui/Badge';
import { Card } from './ui/Card';

function Row({ label, value, sign, children, valueText }: { label: string; value: DecimalString | null; sign: '+' | '−' | '=';
  children?: ReactNode; valueText?: string }) {
  const content = (
    <span className="flex w-full items-center justify-between gap-3 py-2.5">
      <span className="flex items-center gap-1.5 text-sm text-slate-300">
        {children
          ? <ChevronRight className="size-4 text-slate-400 transition-transform duration-200 group-open:rotate-90" aria-hidden />
          : <span className="inline-block size-4" aria-hidden />}
        {label}
      </span>
      <span className="text-sm font-medium text-slate-100 tabular">
        {valueText ?? (
          <><span className={`mr-1 ${sign === '+' ? 'text-emerald-400' : 'text-slate-400'}`} aria-hidden>{sign}</span>{formatBRL(value)}</>
        )}
      </span>
    </span>
  );
  if (!children) return <li className="border-b border-white/[0.06] last:border-0">{content}</li>;
  return (
    <li className="border-b border-white/[0.06] last:border-0">
      <details className="group">
        <summary className="flex cursor-pointer list-none items-center rounded-lg hover:bg-white/[0.02]
          [&::-webkit-details-marker]:hidden">{content}</summary>
        <div className="pb-3 pl-6 text-xs leading-relaxed text-slate-400">{children}</div>
      </details>
    </li>
  );
}

/**
 * Com o Saldo Livre indeterminado, estes avisos repetem o que o bloco "o que falta" já diz (e "usando as estimativas
 * do seu cadastro" nem vale quando não há estimativa): saem da lista para não empilhar alertas.
 */
const COVERED_BY_REASONS = new Set(['MISSING_ESTIMATE', 'SHORT_HISTORY']);

function PaydayPill({ data }: { data: SafeBalanceBreakdown }) {
  return (
    <p className="mt-3 inline-flex items-center gap-2 rounded-full border border-emerald-400/20 bg-emerald-400/[0.07]
      px-3 py-1 text-xs font-medium text-emerald-100">
      <span className="relative flex size-2" aria-hidden>
        <span className="absolute inline-flex size-full animate-ping rounded-full bg-emerald-400 opacity-60" />
        <span className="relative inline-flex size-2 rounded-full bg-emerald-400" />
      </span>
      Próximo salário em {formatDate(data.nextPayday)} · {plural(data.daysRemaining, 'dia', 'dias')}
    </p>
  );
}

/**
 * Indicador principal: quanto dá para investir hoje e o raio-x de cada dedução (PRD §4.1). Indeterminado (PRD §12.2,
 * critério I3): nenhum valor de Saldo Livre, o que falta e como resolver ali mesmo.
 */
export function SafeBalanceCard({ data }: { data: SafeBalanceBreakdown }) {
  const indeterminate = data.status === 'INDETERMINATE' || data.safeToInvest === null;
  const cardWithoutData = data.warnings.some((w) => w.code === 'CARD_WITHOUT_RECENT_DATA');
  const negativeBalance = signOf(data.availableBalance) < 0;
  const warnings = indeterminate ? data.warnings.filter((w) => !COVERED_BY_REASONS.has(w.code)) : data.warnings;
  return (
    <Card aria-labelledby="safe-balance-title" className="relative overflow-hidden">
      <div aria-hidden className="pointer-events-none absolute -top-24 -right-16 size-64 rounded-full bg-emerald-500/10 blur-3xl" />
      <p id="safe-balance-title" className="flex items-center gap-2 text-sm font-medium text-slate-300">
        <ShieldCheck className="size-4 text-emerald-300" aria-hidden /> Saldo Livre para investir hoje
      </p>
      {indeterminate ? (
        <>
          <h2 className="mt-3 flex items-center gap-2 text-2xl font-bold tracking-tight text-slate-50">
            <Sparkles className="size-5 text-emerald-300" aria-hidden /> Falta pouco: ainda não dá para calcular com segurança
          </h2>
          <p className="mt-2 text-sm leading-relaxed text-slate-300">
            Para não mostrar um valor maior do que você pode guardar, precisamos saber quanto vai para o essencial até
            o próximo salário.
          </p>
          <PaydayPill data={data} />
          <MissingEssentialsForm reasons={data.reasons} />
        </>
      ) : (
        <>
          <p className="mt-2 bg-gradient-to-r from-emerald-300 via-teal-200 to-cyan-300 bg-clip-text text-4xl font-bold
            tracking-tight text-transparent tabular sm:text-5xl" data-testid="safe-to-invest">
            {formatBRL(data.safeToInvest)}
          </p>
          <PaydayPill data={data} />
        </>
      )}

      {warnings.length > 0 && <div className="mt-5"><WarningList warnings={warnings} /></div>}

      <h3 className="mt-6 text-xs font-semibold uppercase tracking-wider text-slate-400">
        {indeterminate ? 'O que já sabemos' : 'Como chegamos nesse valor'}
      </h3>
      <ul className="mt-1">
        <Row label="Saldo em conta corrente" value={data.availableBalance} sign="+">
          {data.balances.length > 0 ? (
            <ul className="space-y-1">
              {data.balances.map((b) => (
                <li key={b.accountId} className="flex justify-between gap-2">
                  <span>{b.name} <span className="text-slate-400">(atualizado em {formatShortDate(b.balanceAsOf)})</span></span>
                  <span className="tabular text-slate-300">{formatBRL(b.balance)}</span>
                </li>
              ))}
              {negativeBalance && <li className="text-rose-300">Saldo negativo: você está usando o cheque especial.</li>}
            </ul>
          ) : undefined}
        </Row>
        {/* R-36 (mitigação): sem compras recentes do cartão, "R$ 0,00" pareceria um valor conhecido. */}
        <Row label="Faturas do cartão até o salário" value={data.invoicesTotal} sign="−"
          valueText={cardWithoutData && data.invoices.length === 0 ? 'sem dados recentes' : undefined}>
          {data.invoices.length > 0 ? (
            <ul className="space-y-1">
              {data.invoices.map((inv) => (
                <li key={`${inv.cardId}-${inv.dueDate}`} className="flex justify-between gap-2">
                  <span className="flex flex-wrap items-center gap-1">
                    {inv.cardName}, vence {formatShortDate(inv.dueDate)}
                    {inv.open && <Badge tone="amber">aberta</Badge>}
                    {inv.overdue && <Badge tone="rose">vencida</Badge>}
                  </span>
                  <span className="tabular text-slate-300">{formatBRL(inv.pending)}</span>
                </li>
              ))}
            </ul>
          ) : undefined}
        </Row>
        <Row label="Contas fixas pendentes" value={data.billsTotal} sign="−">
          {data.bills.length > 0 ? (
            <ul className="space-y-1">
              {data.bills.map((b, i) => (
                // Com vários cartões, duas cobranças da mesma conta podem cair em faturas com o mesmo vencimento.
                <li key={`${b.billId}-${b.dueDate}-${i}`} className="flex justify-between gap-2">
                  <span className="flex flex-wrap items-center gap-1">
                    {b.name}, vence {formatShortDate(b.dueDate)}{b.overdue && <Badge tone="rose">vencida</Badge>}
                  </span>
                  <span className="tabular text-slate-300">{formatBRL(b.amount)}</span>
                </li>
              ))}
            </ul>
          ) : undefined}
        </Row>
        <Row label={`Gastos essenciais (${plural(data.daysRemaining, 'dia', 'dias')})`} value={data.essentialTotal} sign="−"
          valueText={data.essentialTotal === null ? 'a informar' : undefined}>
          <ul className="space-y-1">
            {data.essentials.map((e) => (
              <li key={e.category} className="flex justify-between gap-2">
                <span>
                  {/* D-07: a conta é base × dias ÷ dias da base, arredondada só no total; a média é informativa.
                      Sem dados, não há base: mostrar "R$ 0,00 em 30 dias" afirmaria uma janela de gasto zero. */}
                  {e.basis === 'NO_DATA' || e.baseAmount === null || e.dailyAverage === null ? (
                    <>
                      {CATEGORY_LABELS[e.category]}:
                      <span className="text-slate-400"> sem dados: informe uma estimativa {indeterminate ? 'acima' : 'no seu perfil'}</span>
                    </>
                  ) : (
                    <>
                      {CATEGORY_LABELS[e.category]}: {formatBRL(e.baseAmount)} em {e.baseDays} dias → {e.days} dias
                      <span className="text-slate-400"> (≈ {formatBRL(e.dailyAverage)}/dia; {BASIS_LABELS[e.basis]})</span>
                    </>
                  )}
                </span>
                {e.projected !== null && <span className="tabular text-slate-300">{formatBRL(e.projected)}</span>}
              </li>
            ))}
          </ul>
        </Row>
        {!indeterminate && (
          <Row label="Margem de segurança" value={data.safetyMargin} sign="−">
            {data.safetyMarginBasis === 'FLOOR'
              ? 'Valor mínimo de proteção definido no seu perfil.'
              : 'Percentual sobre os compromissos acima, para imprevistos.'}
          </Row>
        )}
      </ul>
      {!indeterminate && (
        <div className="mt-2 flex items-center justify-between border-t border-emerald-400/25 pt-3">
          <span className="text-sm font-semibold text-slate-100">Saldo Livre</span>
          <span className="text-sm font-bold text-emerald-200 tabular">{formatBRL(data.safeToInvest)}</span>
        </div>
      )}
    </Card>
  );
}
