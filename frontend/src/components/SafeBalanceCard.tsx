import { CalendarClock, ChevronDown } from 'lucide-react';
import type { ReactNode } from 'react';
import type { SafeBalanceBreakdown } from '../api/types';
import { type DecimalString, formatBRL, formatDate, formatShortDate, signOf } from '../lib/format';
import { BASIS_LABELS, CATEGORY_LABELS } from '../lib/labels';
import { WarningList } from './WarningList';
import { Card } from './ui/Card';

function Row({ label, value, sign, children }: { label: string; value: DecimalString; sign: '+' | '−' | '=';
  children?: ReactNode }) {
  const content = (
    <span className="flex w-full items-center justify-between gap-3 py-2">
      <span className="flex items-center gap-1 text-sm text-slate-700">
        {children && <ChevronDown className="size-4 text-slate-400 transition-transform group-open:rotate-180" aria-hidden />}
        {label}
      </span>
      <span className={`text-sm font-medium tabular ${sign === '−' ? 'text-slate-900' : 'text-slate-900'}`}>
        <span className="mr-1 text-slate-400" aria-hidden>{sign}</span>{formatBRL(value)}
      </span>
    </span>
  );
  if (!children) return <li className="border-b border-slate-100 last:border-0">{content}</li>;
  return (
    <li className="border-b border-slate-100 last:border-0">
      <details className="group">
        <summary className="flex cursor-pointer list-none items-center [&::-webkit-details-marker]:hidden">{content}</summary>
        <div className="pb-3 pl-5 text-xs text-slate-600">{children}</div>
      </details>
    </li>
  );
}

function Badge({ tone, children }: { tone: 'amber' | 'red'; children: ReactNode }) {
  return (
    <span className={`ml-1 rounded-full px-1.5 py-0.5 text-[10px] font-semibold uppercase
      ${tone === 'red' ? 'bg-red-100 text-red-800' : 'bg-amber-100 text-amber-800'}`}>{children}</span>
  );
}

/** Indicador principal: quanto dá para investir hoje e o raio-x de cada dedução (PRD §4.1). */
export function SafeBalanceCard({ data }: { data: SafeBalanceBreakdown }) {
  const negativeBalance = signOf(data.availableBalance) < 0;
  return (
    <Card aria-labelledby="safe-balance-title">
      <p id="safe-balance-title" className="text-sm font-medium text-slate-600">Saldo Livre para investir hoje</p>
      <p className="mt-1 text-4xl font-bold tracking-tight text-brand-700 tabular sm:text-5xl" data-testid="safe-to-invest">
        {formatBRL(data.safeToInvest)}
      </p>
      <p className="mt-2 flex items-center gap-1.5 text-sm text-slate-600">
        <CalendarClock className="size-4" aria-hidden />
        Próximo salário em {formatDate(data.nextPayday)} · {data.daysRemaining} {data.daysRemaining === 1 ? 'dia' : 'dias'}
      </p>

      <div className="mt-4"><WarningList warnings={data.warnings} /></div>

      <h3 className="mt-5 text-sm font-semibold text-slate-900">Como chegamos nesse valor</h3>
      <ul className="mt-1">
        <Row label="Saldo em conta corrente" value={data.availableBalance} sign="+">
          {data.balances.length > 0 ? (
            <ul className="space-y-1">
              {data.balances.map((b) => (
                <li key={b.accountId} className="flex justify-between gap-2">
                  <span>{b.name} <span className="text-slate-400">(atualizado em {formatShortDate(b.balanceAsOf)})</span></span>
                  <span className="tabular">{formatBRL(b.balance)}</span>
                </li>
              ))}
              {negativeBalance && <li className="text-red-700">Saldo negativo: você está usando o cheque especial.</li>}
            </ul>
          ) : undefined}
        </Row>
        <Row label="Faturas do cartão até o salário" value={data.invoicesTotal} sign="−">
          {data.invoices.length > 0 ? (
            <ul className="space-y-1">
              {data.invoices.map((inv) => (
                <li key={`${inv.cardId}-${inv.dueDate}`} className="flex justify-between gap-2">
                  <span>
                    {inv.cardName}, vence {formatShortDate(inv.dueDate)}
                    {inv.open && <Badge tone="amber">aberta</Badge>}
                    {inv.overdue && <Badge tone="red">vencida</Badge>}
                  </span>
                  <span className="tabular">{formatBRL(inv.pending)}</span>
                </li>
              ))}
            </ul>
          ) : undefined}
        </Row>
        <Row label="Contas fixas pendentes" value={data.billsTotal} sign="−">
          {data.bills.length > 0 ? (
            <ul className="space-y-1">
              {data.bills.map((b) => (
                <li key={`${b.billId}-${b.dueDate}`} className="flex justify-between gap-2">
                  <span>{b.name}, vence {formatShortDate(b.dueDate)}{b.overdue && <Badge tone="red">vencida</Badge>}</span>
                  <span className="tabular">{formatBRL(b.amount)}</span>
                </li>
              ))}
            </ul>
          ) : undefined}
        </Row>
        <Row label={`Gastos essenciais (${data.daysRemaining} dias)`} value={data.essentialTotal} sign="−">
          <ul className="space-y-1">
            {data.essentials.map((e) => (
              <li key={e.category} className="flex justify-between gap-2">
                <span>
                  {CATEGORY_LABELS[e.category]}: {formatBRL(e.dailyAverage)}/dia × {e.days}
                  <span className="text-slate-400"> ({BASIS_LABELS[e.basis]})</span>
                </span>
                <span className="tabular">{formatBRL(e.projected)}</span>
              </li>
            ))}
          </ul>
        </Row>
        <Row label="Margem de segurança" value={data.safetyMargin} sign="−">
          {data.safetyMarginBasis === 'FLOOR'
            ? 'Valor mínimo de proteção definido no seu perfil.'
            : 'Percentual sobre os compromissos acima, para imprevistos.'}
        </Row>
      </ul>
      <div className="mt-2 flex items-center justify-between border-t-2 border-slate-900 pt-2">
        <span className="text-sm font-semibold">Saldo Livre</span>
        <span className="text-sm font-bold tabular">{formatBRL(data.safeToInvest)}</span>
      </div>
    </Card>
  );
}
