import type { Warning } from '../api/types';
import { formatBRL } from '../lib/format';
import { WARNING_TITLES, WARNING_TONES, bySeverity } from '../lib/labels';
import { Alert } from './ui/Alert';

/** Renderiza os avisos do backend, do mais grave para o mais leve, sem descartar nenhum. */
export function WarningList({ warnings }: { warnings: Warning[] }) {
  if (warnings.length === 0) return null;
  return (
    <ul className="space-y-2" aria-label="Avisos">
      {[...warnings].sort(bySeverity).map((w, i) => (
        <li key={`${w.code}-${i}`}>
          <Alert tone={WARNING_TONES[w.code]} title={WARNING_TITLES[w.code]}>
            {w.message}
            {w.code === 'COMMITMENTS_EXCEED_BALANCE' && w.amount && (
              <span className="mt-1 block font-semibold tabular">Faltam {formatBRL(w.amount)}</span>
            )}
          </Alert>
        </li>
      ))}
    </ul>
  );
}
