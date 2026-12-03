import { CheckCircle2, X } from 'lucide-react';
import { useEffect } from 'react';

/** Aviso discreto e temporário (some sozinho). Anunciado por leitores de tela sem roubar o foco. */
export function Toast({ message, onDismiss, durationMs = 4500 }: { message: string | null; onDismiss: () => void;
  durationMs?: number }) {
  useEffect(() => {
    if (!message) return;
    const id = window.setTimeout(onDismiss, durationMs);
    return () => window.clearTimeout(id);
  }, [message, onDismiss, durationMs]);

  return (
    <div aria-live="polite" className="pointer-events-none fixed inset-x-0 bottom-24 z-50 flex justify-center px-4 sm:bottom-6">
      {message && (
        <div role="status" className="animate-rise pointer-events-auto flex max-w-md items-center gap-3 rounded-xl border
          border-emerald-400/25 bg-ink-900/95 px-4 py-3 text-sm text-slate-100 shadow-xl shadow-black/50 backdrop-blur-xl">
          <CheckCircle2 className="size-4 shrink-0 text-emerald-300" aria-hidden />
          <span>{message}</span>
          <button type="button" onClick={onDismiss} aria-label="Fechar aviso"
            className="-mr-1 inline-flex size-8 items-center justify-center rounded-lg text-slate-400 hover:text-slate-100">
            <X className="size-4" aria-hidden />
          </button>
        </div>
      )}
    </div>
  );
}
