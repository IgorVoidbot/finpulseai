import type { AssetClass, PlanView } from '../api/types';

/** Grupos visuais da barra (a reserva e a sobra das cotas inteiras ficam juntas em "Liquidez"). */
const SEGMENTS = [
  { key: 'FIXED_INCOME', label: 'Renda Fixa', color: 'from-teal-400 to-emerald-400', dot: 'bg-emerald-400' },
  { key: 'EQUITY', label: 'Ações/ETFs', color: 'from-indigo-400 to-violet-400', dot: 'bg-indigo-400' },
  { key: 'REIT', label: 'FIIs', color: 'from-amber-300 to-orange-400', dot: 'bg-amber-300' },
  { key: 'LIQUID', label: 'Liquidez', color: 'from-cyan-300 to-sky-400', dot: 'bg-cyan-300' },
] as const;

type SegmentKey = (typeof SEGMENTS)[number]['key'];

const GROUP: Record<AssetClass, SegmentKey> = {
  RESERVE_LIQUID: 'LIQUID', FIXED_INCOME: 'FIXED_INCOME', EQUITY: 'EQUITY', REIT: 'REIT',
};

/**
 * Larguras (%) de cada grupo. Number() aqui só alimenta CSS: nenhum valor é exibido nem enviado a partir disso.
 * Os valores em reais na tela continuam sendo as strings do backend.
 */
function segmentWidths(plan: Pick<PlanView, 'items' | 'leftover'>): Record<SegmentKey, number> {
  const sums: Record<SegmentKey, number> = { FIXED_INCOME: 0, EQUITY: 0, REIT: 0, LIQUID: 0 };
  for (const i of plan.items) sums[GROUP[i.assetClass]] += Number(i.amount);
  sums.LIQUID += Number(plan.leftover);
  const total = Object.values(sums).reduce((a, b) => a + b, 0);
  const out = { ...sums };
  for (const k of Object.keys(out) as SegmentKey[]) out[k] = total > 0 ? (sums[k] / total) * 100 : 0;
  return out;
}

/** Barra horizontal segmentada com a proporção de cada classe no aporte de hoje. */
export function AllocationBar({ plan }: { plan: Pick<PlanView, 'items' | 'leftover'> }) {
  const widths = segmentWidths(plan);
  const present = SEGMENTS.filter((s) => widths[s.key] > 0);
  if (present.length === 0) return null;
  return (
    <figure className="mt-4" aria-label="Divisão do aporte por classe">
      <div className="flex h-2.5 gap-0.5 overflow-hidden rounded-full bg-white/[0.06]">
        {present.map((s) => (
          <div key={s.key} data-testid={`segment-${s.key}`} title={s.label}
            className={`h-full bg-gradient-to-r ${s.color} transition-[width] duration-500 first:rounded-l-full last:rounded-r-full`}
            style={{ width: `${widths[s.key]}%` }} />
        ))}
      </div>
      <figcaption className="mt-2 flex flex-wrap gap-x-4 gap-y-1 text-xs text-slate-400">
        {present.map((s) => (
          <span key={s.key} className="inline-flex items-center gap-1.5">
            <span className={`size-2 rounded-full ${s.dot}`} aria-hidden /> {s.label}
          </span>
        ))}
      </figcaption>
    </figure>
  );
}
