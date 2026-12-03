import { keepPreviousData, useQuery } from '@tanstack/react-query';
import { AlertTriangle, TrendingUp } from 'lucide-react';
import { type CSSProperties, useId, useState } from 'react';
import { Bar, BarChart, CartesianGrid, ResponsiveContainer, Tooltip, XAxis, YAxis } from 'recharts';
import { planApi } from '../api/endpoints';
import type { Horizon, ProjectionResult } from '../api/types';
import { formatBRL, formatPercent } from '../lib/format';
import { SLIDER_MIN, SLIDER_STEP, sliderMax } from '../lib/slider';
import { useDebouncedValue } from '../lib/useDebouncedValue';
import { Card } from './ui/Card';
import { ErrorState } from './ui/States';

export const DEBOUNCE_MS = 350;

/** Ordem única para barras, legenda e tooltip. */
const SERIES = [
  { key: 'checking', label: 'Parado na conta', from: '#94a3b8', to: '#475569' },
  { key: 'savings', label: 'Poupança', from: '#7dd3fc', to: '#0284c7' },
  { key: 'fixedIncome', label: 'Renda fixa (líquido de IR)', from: '#6ee7b7', to: '#059669' },
  { key: 'equityBase', label: 'Ações (cenário base)', from: '#a5b4fc', to: '#4f46e5' },
] as const;

/*
 * Number() abaixo só posiciona o controle deslizante e define a escala dele (geometria da UI). O valor simulado
 * e exibido continua sendo a string decimal: a original do backend, ou "<inteiro>.00" escolhido no slider.
 */

/** Posição inicial do slider a partir do aporte simulado ("300.00" → 300), dentro da faixa. */
function initialSliderValue(decimal: string, max: number): number {
  const stepped = Math.round(Number(decimal) / SLIDER_STEP) * SLIDER_STEP;
  return Math.min(max, Math.max(SLIDER_MIN, Number.isFinite(stepped) ? stepped : SLIDER_MIN));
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
    <div className="rounded-xl border border-white/10 bg-ink-900/90 p-3 text-xs shadow-xl shadow-black/50 backdrop-blur-xl">
      <p className="mb-1 font-semibold text-slate-100">Em {label}</p>
      {SERIES.map((s) => (
        <p key={s.key} className="flex items-center justify-between gap-4 py-0.5 text-slate-300">
          <span className="inline-flex items-center gap-1.5">
            <span className="size-2 rounded-full" style={{ background: s.from }} />{s.label}
          </span>
          <span className="tabular text-slate-50">{formatBRL(row.raw[s.key])}</span>
        </p>
      ))}
    </div>
  );
}

/**
 * Destaque visual de "queda": o valor do cenário, em dinheiro de hoje, ficou abaixo do total investido.
 * Só compara dois valores vindos do backend para escolher o estilo; nada é calculado nem exibido a partir disso.
 */
function losesPurchasingPower(realValue: string, invested: string): boolean {
  return Number(realValue) < Number(invested);
}

export function CompoundSimulatorChart({ initialMonthly, initialProjection }: { initialMonthly: string;
  initialProjection: ProjectionResult | null }) {
  const sliderId = useId();
  const gradientId = useId().replace(/:/g, '');
  const max = sliderMax(initialMonthly);
  // null = slider ainda não mexido: vale o aporte exato do plano (ex.: 4.464,08), com a projeção que veio junto.
  const [picked, setPicked] = useState<number | null>(null);
  const position = picked ?? initialSliderValue(initialMonthly, max);
  const monthly = picked === null ? initialMonthly : `${picked}.00`;
  const debounced = useDebouncedValue(monthly, DEBOUNCE_MS);

  const simulation = useQuery({
    queryKey: ['simulation', debounced],
    queryFn: ({ signal }) => planApi.simulation(debounced, signal),
    // Sem "piscar" ao arrastar: mantém o resultado anterior até o novo chegar.
    placeholderData: keepPreviousData,
    initialData: debounced === initialMonthly && initialProjection ? initialProjection : undefined,
    staleTime: 5 * 60_000,
  });

  const data = simulation.data;
  const updating = simulation.isFetching || monthly !== debounced;
  const fill = ((position - SLIDER_MIN) / (max - SLIDER_MIN)) * 100;

  return (
    <Card title={<span className="flex items-center gap-2"><TrendingUp className="size-5 text-cyan-300" aria-hidden /> Quanto isso pode virar</span>}>
      <div className="flex flex-wrap items-end justify-between gap-2">
        <label htmlFor={sliderId} className="block text-sm text-slate-300">
          Se você aportar <strong className="text-lg text-slate-50 tabular">{formatBRL(monthly)}</strong> por mês
        </label>
        <span className="text-xs text-slate-400 tabular">{formatBRL(`${SLIDER_MIN}.00`)} – {formatBRL(`${max}.00`)}</span>
      </div>
      <input id={sliderId} type="range" min={SLIDER_MIN} max={max} step={SLIDER_STEP} value={position}
        onChange={(e) => setPicked(Number(e.target.value))}
        aria-valuetext={formatBRL(monthly)}
        style={{ '--fill': `${Math.min(100, Math.max(0, fill))}%` } as CSSProperties}
        className="fp-range mt-2 h-11 w-full cursor-pointer" />

      {simulation.isError && !data && (
        <ErrorState message={simulation.error.message} onRetry={() => void simulation.refetch()} />
      )}

      {data && (
        <div aria-busy={updating} className={`transition-opacity duration-300 ${updating ? 'opacity-60' : 'opacity-100'}`}>
          <ul className="mt-3 flex flex-wrap gap-x-4 gap-y-1 text-xs text-slate-400" aria-label="Legenda do gráfico">
            {SERIES.map((s) => (
              <li key={s.key} className="inline-flex items-center gap-1.5">
                <span className="size-2.5 rounded-sm" style={{ background: `linear-gradient(${s.from}, ${s.to})` }} aria-hidden />
                {s.label}
              </li>
            ))}
          </ul>
          <div className="mt-2 h-64 w-full" aria-hidden>
            <ResponsiveContainer width="100%" height="100%">
              <BarChart data={chartData(data.horizons)} margin={{ top: 8, right: 4, left: 4, bottom: 0 }} barCategoryGap="22%">
                <defs>
                  {SERIES.map((s) => (
                    <linearGradient key={s.key} id={`${gradientId}-${s.key}`} x1="0" y1="0" x2="0" y2="1">
                      <stop offset="0%" stopColor={s.from} stopOpacity={0.95} />
                      <stop offset="100%" stopColor={s.to} stopOpacity={0.75} />
                    </linearGradient>
                  ))}
                </defs>
                <CartesianGrid vertical={false} stroke="rgba(255,255,255,0.04)" />
                <XAxis dataKey="name" tick={{ fontSize: 12, fill: '#94a3b8' }} axisLine={false} tickLine={false} />
                <YAxis width={68} tick={{ fontSize: 11, fill: '#64748b' }} axisLine={false} tickLine={false}
                  tickFormatter={(v: number) => `${Math.round(v / 1000)} mil`} />
                <Tooltip content={<ChartTooltip />} cursor={{ fill: 'rgba(255,255,255,0.03)' }} />
                {SERIES.map((s) => (
                  <Bar key={s.key} dataKey={s.key} name={s.label} fill={`url(#${gradientId}-${s.key})`}
                    radius={[6, 6, 0, 0]} maxBarSize={36} isAnimationActive={false} />
                ))}
              </BarChart>
            </ResponsiveContainer>
          </div>

          {/* Resumo textual (acessível). */}
          <div className="mt-4 overflow-x-auto rounded-xl border border-white/[0.06]">
            <table className="w-full text-left text-xs">
              <caption className="sr-only">Simulação de aportes mensais por horizonte</caption>
              <thead className="bg-white/[0.02] text-slate-400">
                <tr>
                  <th scope="col" className="px-3 py-2 font-medium">Em</th>
                  <th scope="col" className="px-3 py-2 font-medium">Você investe</th>
                  <th scope="col" className="px-3 py-2 font-medium">Poupança</th>
                  <th scope="col" className="px-3 py-2 font-medium">Renda fixa*</th>
                  <th scope="col" className="px-3 py-2 font-medium">
                    Renda fixa real<span className="block font-normal text-slate-400">em dinheiro de hoje</span>
                  </th>
                </tr>
              </thead>
              <tbody className="tabular text-slate-200">
                {data.horizons.map((h) => (
                  <tr key={h.months} className="border-t border-white/[0.05]">
                    <th scope="row" className="px-3 py-2 font-sans font-medium text-slate-300">{yearsLabel(h.months)}</th>
                    <td className="whitespace-nowrap px-3 py-2">{formatBRL(h.invested)}</td>
                    <td className="whitespace-nowrap px-3 py-2">{formatBRL(h.savings.nominal)}</td>
                    <td className="whitespace-nowrap px-3 py-2 font-semibold text-emerald-200">{formatBRL(h.fixedIncome.net)}</td>
                    <td className="whitespace-nowrap px-3 py-2">{formatBRL(h.fixedIncome.netReal)}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>

          <h3 className="mt-6 text-sm font-semibold text-slate-100">Ações: uma faixa, não uma promessa</h3>
          <ul className="mt-2 grid gap-3 md:grid-cols-3">
            {data.horizons.map((h) => {
              const eq = h.equityBeforeTax;
              const lossInRealTerms = losesPurchasingPower(eq.pessimistic.real, h.invested);
              return (
                <li key={h.months} data-testid={`equity-${h.months}`}
                  className="flex flex-col rounded-xl border border-white/[0.06] bg-white/[0.02] p-3 text-xs">
                  <p className="font-semibold text-slate-100">{yearsLabel(h.months)}</p>
                  <p className="text-slate-400">investido <span className="tabular">{formatBRL(h.invested)}</span></p>
                  <dl className="mt-2 space-y-1">
                    {([['Pessimista', eq.pessimistic.nominal, 'text-slate-300'], ['Base', eq.base.nominal, 'text-indigo-200'],
                      ['Otimista', eq.optimistic.nominal, 'text-emerald-200']] as const).map(([label, value, tone]) => (
                      <div key={label} className="flex justify-between gap-2">
                        <dt className="text-slate-400">{label}</dt>{' '}
                        <dd className={`tabular ${tone}`}>{formatBRL(value)}</dd>
                      </div>
                    ))}
                  </dl>
                  {lossInRealTerms && (
                    <p className="mt-2 flex gap-1.5 rounded-lg border border-amber-400/20 bg-amber-400/[0.06] p-2 text-amber-100/90">
                      <AlertTriangle className="mt-px size-3.5 shrink-0 text-amber-300" aria-hidden />
                      <span>
                        No cenário de queda, vale <span className="tabular">{formatBRL(eq.pessimistic.real)}</span> em
                        dinheiro de hoje: perde poder de compra.
                      </span>
                    </p>
                  )}
                </li>
              );
            })}
          </ul>

          <p className="mt-4 text-[11px] leading-relaxed text-slate-400">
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
