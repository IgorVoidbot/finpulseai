import type { ReactNode } from 'react';

export type BadgeTone = 'emerald' | 'amber' | 'rose' | 'sky' | 'slate' | 'indigo';

const tones: Record<BadgeTone, string> = {
  emerald: 'border-emerald-400/30 bg-emerald-400/10 text-emerald-200',
  amber: 'border-amber-400/30 bg-amber-400/10 text-amber-200',
  rose: 'border-rose-400/30 bg-rose-400/10 text-rose-200',
  sky: 'border-sky-400/30 bg-sky-400/10 text-sky-200',
  slate: 'border-white/10 bg-white/[0.04] text-slate-300',
  indigo: 'border-indigo-400/30 bg-indigo-400/10 text-indigo-200',
};

export function Badge({ tone = 'slate', children, className = '' }: { tone?: BadgeTone; children: ReactNode;
  className?: string }) {
  return (
    <span className={`inline-flex items-center gap-1 rounded-full border px-2 py-0.5 text-[11px] font-semibold
      ${tones[tone]} ${className}`}>{children}</span>
  );
}
