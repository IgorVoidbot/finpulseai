import { X } from 'lucide-react';
import { type ReactNode, useEffect, useId, useRef } from 'react';

/** Diálogo acessível: foco inicial, Esc fecha, folha inferior no celular e janela central no desktop. */
export function Modal({ title, onClose, children }: { title: string; onClose: () => void; children: ReactNode }) {
  const titleId = useId();
  const panel = useRef<HTMLDivElement>(null);
  // Ref: o foco inicial roda só ao abrir, mesmo que o pai recrie onClose a cada renderização (ex.: ao digitar).
  const closeRef = useRef(onClose);
  useEffect(() => { closeRef.current = onClose; }, [onClose]);

  useEffect(() => {
    const previous = document.activeElement as HTMLElement | null;
    const target = panel.current?.querySelector<HTMLElement>('input, select, textarea')
      ?? panel.current?.querySelector<HTMLElement>('button');
    target?.focus();
    const onKey = (e: KeyboardEvent) => { if (e.key === 'Escape') closeRef.current(); };
    document.addEventListener('keydown', onKey);
    return () => {
      document.removeEventListener('keydown', onKey);
      previous?.focus();
    };
  }, []);

  return (
    <div className="fixed inset-0 z-40 flex items-end justify-center bg-ink-950/70 backdrop-blur-sm sm:items-center"
      onMouseDown={(e) => { if (e.target === e.currentTarget) closeRef.current(); }}>
      <div ref={panel} role="dialog" aria-modal="true" aria-labelledby={titleId}
        className="animate-rise max-h-[90dvh] w-full overflow-y-auto rounded-t-2xl border border-white/10 bg-ink-900
          p-5 pb-[max(1.25rem,env(safe-area-inset-bottom))] shadow-2xl shadow-black/60 sm:max-w-md sm:rounded-2xl">
        <div className="mb-4 flex items-center justify-between">
          <h2 id={titleId} className="text-lg font-semibold text-slate-50">{title}</h2>
          <button type="button" onClick={onClose} aria-label="Fechar"
            className="inline-flex size-11 items-center justify-center rounded-lg text-slate-400 hover:bg-white/[0.06] hover:text-slate-100">
            <X className="size-5" aria-hidden />
          </button>
        </div>
        {children}
      </div>
    </div>
  );
}
