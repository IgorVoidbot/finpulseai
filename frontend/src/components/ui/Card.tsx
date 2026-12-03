import type { HTMLAttributes, ReactNode } from 'react';

interface Props extends Omit<HTMLAttributes<HTMLElement>, 'title'> {
  title?: ReactNode;
  action?: ReactNode;
}

/** Superfície padrão do tema Obsidian: vidro fosco, realce superior fino e borda que acende no hover. */
export const GLASS = 'rounded-2xl border border-white/[0.08] bg-ink-900/80 shadow-[inset_0_1px_0_rgba(255,255,255,0.07)] backdrop-blur-xl';

export function Card({ title, action, className = '', children, ...rest }: Props) {
  return (
    <section {...rest}
      className={`${GLASS} animate-rise p-4 transition-colors duration-300 hover:border-white/[0.14] sm:p-6 ${className}`}>
      {(title || action) && (
        <header className="mb-4 flex items-center justify-between gap-2">
          {title && <h2 className="text-base font-semibold tracking-tight text-slate-50">{title}</h2>}
          {action}
        </header>
      )}
      {children}
    </section>
  );
}
