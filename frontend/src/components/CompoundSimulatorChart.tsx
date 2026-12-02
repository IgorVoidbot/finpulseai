import { keepPreviousData, useQuery } from '@tanstack/react-query';
import { TrendingUp } from 'lucide-react';
import { useId, useState } from 'react';
import { Bar, BarChart, CartesianGrid, Legend, ResponsiveContainer, Tooltip, XAxis, YAxis } from 'recharts';
import { planApi } from '../api/endpoints';
import type { Horizon, ProjectionResult } from '../api/types';
import { formatBRL, formatPercent } from '../lib/format';
import { useDebouncedValue } from '../lib/useDebouncedValue';
import { Card } from './ui/Card';
import { ErrorState } from './ui/States';

export const SLIDER_MIN = 10;
export const SLIDER_MAX = 2000;
export const SLIDER_STEP = 10;
export const DEBOUNCE_MS = 350;

const SERIES = [
  { key: 'checking', label: 'Parado na conta', color: '#94a3b8' },
  { key: 'savings', label: 'Poupança', color: '#38bdf8' },
  { key: 'fixedIncome', label: 'Renda fixa (líquido de IR)', color: '#0d9488' },
  { key: 'equityBase', label: 'Ações (cenário base)', color: '#6366f1' },
] as const;

/** Posição inicial do slider a partir do aporte simulado ("300.00" → 300), limitada à faixa. Só UI. */
function initialSliderValue(decimal: string): number {
  // Number() sobre a parte inteira serve apenas para posicionar o controle deslizante.
  const reais = Number(decimal.split('.')[0]);
  const stepped = Math.round(reais / SLIDER_STEP) * SLIDER_STEP;
  return Math.min(SLIDER_MAX, Math.max(SLIDER_MIN, Number.isFinite(stepped) ? stepped : SLIDER_MIN));
}

function yearsLabel(months: number): string {
  const years = months / 12;
  return years === 1 ? '1 ano' : `${years} anos`;
}

/**
 * Dados do gráfico: o Recharts precisa de números para desenhar as barras. A conversão é feita só aqui, para
 * a geometria; rótulos e tooltip usam sempre as strings originais formatadas (nenhum valor é calculado no front).
 */
function chartData(horizons: Horizon[]) {
  return horizons.map((h) => {
    const raw = { checking: h.checkingAccount.nominal, savings: h.savings.nominal, fixedIncome: h.fixedIncome.net,
      equityBase: h.equityBeforeTax.base.nominal };
    return {
      name: yearsLabel(h.months),
      raw,
      checking: Number(raw.checking), savings: Number(raw.savings),
      fixedIncome: Number(raw.fixedIncome), equityBase: Number(raw.equityBase),
    };
  });
}

type ChartRow = ReturnType<typeof chartData>[number];

function ChartTooltip({ active, payload, label }: { active?: boolean; payload?: { dataKey?: unknown; payload: ChartRow }[];
  label?: string }) {
  if (!active || !payload?.length) return null;
  const row = payload[0]?.payload;
  if (!row) return null;
  return (
    <div className="rounded-lg bg-white p-2 text-xs shadow ring-1 ring-slate-200">
      <p className="font-semibold">{label}</p>
      {SERIES.map((s) => (
        <p key={s.key} className="tabular"><span style={{ color: s.color }}>●</span> {s.label}: {formatBRL(row.raw[s.key])}</p>
      ))}
    </div>
  );
}

/**
 * Destaque visual de "queda": o valor do cenário, em dinheiro de hoje, ficou abaixo do total investido.
 * Só compara dois valores vindos do backend para escolher a cor; nada é calculado nem exibido a partir disso.
 */
function losesPurchasingPower(realValue: string, invested: string): boolean {
  return Number(realValue) < Number(invested);
}

export function CompoundSimulatorChart({ initialMonthly, initialProjection }: { initialMonthly: string;
  initialProjection: ProjectionResult | null }) {
  const sliderId = useId();
  const [monthly, setMonthly] = useState(() => initialSliderValue(initialMonthly));
  const debounced = useDebouncedValue(monthly, DEBOUNCE_MS);
  const monthlyDecimal = `${debounced}.00`;
  const initialDecimal = `${initialSliderValue(initialMonthly)}.00`;

  const simulation = useQuery({
    queryKey: ['simulation', monthlyDecimal],
    queryFn: ({ signal }) => planApi.simulation(monthlyDecimal, signal),
    // Sem "piscar" ao arrastar: mantém o resultado anterior até o novo chegar.
    placeholderData: keepPreviousData,
    initialData: monthlyDecimal === initialDecimal && initialProjection ? initialProjection : undefined,
    staleTime: 5 * 60_000,
  });

  const data = simulation.data;
  const updating = simulation.isFetching || monthly !== debounced;

  return (
    <Card title={<span className="flex items-center gap-2"><TrendingUp className="size-5 text-brand-700" aria-hidden /> Quanto isso pode virar</span>}>
      <label htmlFor={sliderId} className="block text-sm text-slate-700">
        Se você aportar <strong className="tabular text-slate-900">{formatBRL(`${monthly}.00`)}</strong> por mês
      </label>
      <input id={sliderId} type="range" min={SLIDER_MIN} max={SLIDER_MAX} step={SLIDER_STEP} value={monthly}
        onChange={(e) => setMonthly(Number(e.target.value))}
        aria-valuetext={formatBRL(`${monthly}.00`)}
        className="mt-2 h-11 w-full accent-brand-700" />

      {simulation.isError && !data && (
        <ErrorState message={simulation.error.message} onRetry={() => void simulation.refetch()} />
      )}

      {data && (
        <div aria-busy={updating} className={`transition-opacity ${updating ? 'opacity-60' : 'opacity-100'}`}>
          <div className="mt-3 h-56 w-full" aria-hidden>
            <ResponsiveContainer width="100%" height="100%">
              <BarChart data={chartData(data.horizons)} margin={{ top: 8, right: 4, left: 4, bottom: 0 }}>
                <CartesianGrid strokeDasharray="3 3" vertical={false} stroke="#e2e8f0" />
                <XAxis dataKey="name" tick={{ fontSize: 12 }} />
                <YAxis width={56} tick={{ fontSize: 11 }} tickFormatter={(v: number) => `${Math.round(v / 1000)} mil`} />
                <Tooltip content={<ChartTooltip />} />
                <Legend wrapperStyle={{ fontSize: 11 }} />
                {SERIES.map((s) => <Bar key={s.key} dataKey={s.key} name={s.label} fill={s.color} radius={[4, 4, 0, 0]} isAnimationActive={false} />)}
              </BarChart>
            </ResponsiveContainer>
          </div>

          {/* Resumo textual (acessível) e cenários de ações, incluindo o de queda. */}
          <div className="mt-3 overflow-x-auto">
            <table className="w-full text-left text-xs">
              <caption className="sr-only">Simulação de aportes mensais por horizonte</caption>
              <thead className="text-slate-500">
                <tr>
                  <th scope="col" className="py-1 pr-2 font-medium">Em</th>
                  <th scope="col" className="py-1 pr-2 font-medium">Você investe</th>
                  <th scope="col" className="py-1 pr-2 font-medium">Parado</th>
                  <th scope="col" className="py-1 pr-2 font-medium">Poupança</th>
                  <th scope="col" className="py-1 pr-2 font-medium">Renda fixa*</th>
                </tr>
              </thead>
              <tbody className="tabular">
                {data.horizons.map((h) => (
                  <tr key={h.months} className="border-t border-slate-100">
                    <th scope="row" className="py-1.5 pr-2 font-medium">{yearsLabel(h.months)}</th>
                    <td className="py-1.5 pr-2">{formatBRL(h.invested)}</td>
                    <td className="py-1.5 pr-2">{formatBRL(h.checkingAccount.nominal)}</td>
                    <td className="py-1.5 pr-2">{formatBRL(h.savings.nominal)}</td>
                    <td className="py-1.5 pr-2 font-semibold">{formatBRL(h.fixedIncome.net)}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>

          <h3 className="mt-4 text-sm font-semibold">Ações: uma faixa, não uma promessa</h3>
          <ul className="mt-1 space-y-2">
            {data.horizons.map((h) => {
              const eq = h.equityBeforeTax;
              const lossInRealTerms = losesPurchasingPower(eq.pessimistic.real, h.invested);
              return (
                <li key={h.months} className="rounded-xl bg-slate-50 p-2.5 text-xs" data-testid={`equity-${h.months}`}>
                  <p className="font-medium text-slate-900">{yearsLabel(h.months)} (investido {formatBRL(h.invested)})</p>
                  <p className="mt-0.5 tabular">
                    <span className={lossInRealTerms ? 'font-semibold text-red-700' : ''}>
                      Pessimista {formatBRL(eq.pessimistic.nominal)}
                    </span>
                    {' · '}Base {formatBRL(eq.base.nominal)}{' · '}Otimista {formatBRL(eq.optimistic.nominal)}
                  </p>
                  {lossInRealTerms && (
                    <p className="mt-0.5 text-red-700">
                      No cenário de queda, vale {formatBRL(eq.pessimistic.real)} em dinheiro de hoje: perde poder de compra.
                    </p>
                  )}
                </li>
              );
            })}
          </ul>

          <p className="mt-3 text-[11px] leading-relaxed text-slate-500">
            *Renda fixa a 100% do CDI ({formatPercent(data.assumptions.fixedIncomeMonthly)} ao mês), já descontado o IR
            regressivo de cada aporte. Poupança {data.assumptions.savingsSelicRule ? 'na regra de 70% da Selic' : 'a 0,5% ao mês'}.
            Ações antes de impostos, cenários anuais de {formatPercent(data.assumptions.equityPessimisticNominalAnnual)},
            {' '}{formatPercent(data.assumptions.equityBaseNominalAnnual)} e {formatPercent(data.assumptions.equityOptimisticNominalAnnual)} (nominais).
            Simulação educacional: não é garantia de rentabilidade.
          </p>
        </div>
      )}
    </Card>
  );
}
