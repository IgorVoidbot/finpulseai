import { AlertTriangle, CheckCircle2, Info, XCircle } from 'lucide-react';
import type { ReactNode } from 'react';

export type AlertTone = 'info' | 'warning' | 'danger' | 'success';

const tones: Record<AlertTone, { box: string; icon: string; Icon: typeof Info }> = {
  info: { box: 'border-sky-400/20 bg-sky-400/[0.06] text-sky-100', icon: 'text-sky-300', Icon: Info },
  warning: { box: 'border-amber-400/25 bg-amber-400/[0.07] text-amber-100', icon: 'text-amber-300', Icon: AlertTriangle },
  danger: { box: 'border-rose-400/30 bg-rose-500/[0.08] text-rose-100', icon: 'text-rose-300', Icon: XCircle },
  success: { box: 'border-emerald-400/25 bg-emerald-400/[0.07] text-emerald-100', icon: 'text-emerald-300', Icon: CheckCircle2 },
};

export function Alert({ tone = 'info', title, children }: { tone?: AlertTone; title?: string; children: ReactNode }) {
  const { box, icon, Icon } = tones[tone];
  return (
    <div role={tone === 'danger' ? 'alert' : 'status'} className={`flex gap-3 rounded-xl border p-3 text-sm ${box}`}>
      <Icon className={`mt-0.5 size-4 shrink-0 ${icon}`} aria-hidden />
      <div className="min-w-0">
        {title && <p className="font-semibold">{title}</p>}
        <div className="opacity-90">{children}</div>
      </div>
    </div>
  );
}
