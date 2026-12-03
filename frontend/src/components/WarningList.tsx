import { ArrowRight } from 'lucide-react';
import { Link, useInRouterContext } from 'react-router';
import type { Warning } from '../api/types';
import { formatBRL } from '../lib/format';
import { WARNING_TITLES, WARNING_TONES, bySeverity } from '../lib/labels';
import { Alert } from './ui/Alert';

/** Avisos que têm uma tela para resolver: viram link. */
const ACTION_LINKS: Partial<Record<Warning['code'], { to: string; label: string }>> = {
  OVERDUE_BILL: { to: '/contas-fixas', label: 'Ver contas fixas' },
};

/** Renderiza os avisos do backend, do mais grave para o mais leve, sem descartar nenhum. */
export function WarningList({ warnings }: { warnings: Warning[] }) {
  const inRouter = useInRouterContext();
  if (warnings.length === 0) return null;
  return (
    <ul className="space-y-2" aria-label="Avisos">
      {[...warnings].sort(bySeverity).map((w, i) => {
        const action = inRouter ? ACTION_LINKS[w.code] : undefined;
        const alert = (
          <Alert tone={WARNING_TONES[w.code]} title={WARNING_TITLES[w.code]}>
            {w.message}
            {w.code === 'COMMITMENTS_EXCEED_BALANCE' && w.amount && (
              <span className="mt-1 block font-semibold tabular">Faltam {formatBRL(w.amount)}</span>
            )}
            {action && (
              <span className="mt-1 inline-flex items-center gap-1 font-semibold underline-offset-2 group-hover:underline">
                {action.label} <ArrowRight className="size-3.5" aria-hidden />
              </span>
            )}
          </Alert>
        );
        return (
          <li key={`${w.code}-${i}`}>
            {action ? (
              <Link to={action.to} className="group block rounded-xl transition-transform hover:-translate-y-px">{alert}</Link>
            ) : alert}
          </li>
        );
      })}
    </ul>
  );
}
