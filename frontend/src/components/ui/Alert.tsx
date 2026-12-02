import { AlertTriangle, CheckCircle2, Info, XCircle } from 'lucide-react';
import type { ReactNode } from 'react';

export type AlertTone = 'info' | 'warning' | 'danger' | 'success';

const tones: Record<AlertTone, { box: string; Icon: typeof Info }> = {
  info: { box: 'bg-sky-50 text-sky-900 ring-sky-200', Icon: Info },
  warning: { box: 'bg-amber-50 text-amber-900 ring-amber-200', Icon: AlertTriangle },
  danger: { box: 'bg-red-50 text-red-900 ring-red-200', Icon: XCircle },
  success: { box: 'bg-emerald-50 text-emerald-900 ring-emerald-200', Icon: CheckCircle2 },
};

export function Alert({ tone = 'info', title, children }: { tone?: AlertTone; title?: string; children: ReactNode }) {
  const { box, Icon } = tones[tone];
  return (
    <div role={tone === 'danger' ? 'alert' : 'status'} className={`flex gap-3 rounded-xl p-3 text-sm ring-1 ${box}`}>
      <Icon className="mt-0.5 size-4 shrink-0" aria-hidden />
      <div>
        {title && <p className="font-semibold">{title}</p>}
        <div>{children}</div>
      </div>
    </div>
  );
}
