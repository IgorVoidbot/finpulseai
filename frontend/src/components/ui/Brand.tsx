import { Activity } from 'lucide-react';

/** Logo do FinPulse: ícone de pulso em gradiente esmeralda/ciano. */
export function Brand({ size = 'md' }: { size?: 'md' | 'lg' }) {
  const box = size === 'lg' ? 'size-10' : 'size-8';
  return (
    <span className="inline-flex items-center gap-2.5">
      <span className={`${box} inline-flex items-center justify-center rounded-xl bg-gradient-to-br from-emerald-400
        to-cyan-400 shadow-lg shadow-emerald-500/30`}>
        <Activity className={size === 'lg' ? 'size-5' : 'size-4'} strokeWidth={2.6} color="#060913" aria-hidden />
      </span>
      <span className={`${size === 'lg' ? 'text-xl' : 'text-base'} font-bold tracking-tight`}>
        Fin<span className="bg-gradient-to-r from-emerald-300 to-cyan-300 bg-clip-text text-transparent">Pulse</span>
      </span>
    </span>
  );
}
