import type { ButtonHTMLAttributes } from 'react';

type Variant = 'primary' | 'secondary' | 'ghost' | 'danger';

const styles: Record<Variant, string> = {
  primary: `bg-gradient-to-r from-emerald-400 to-cyan-400 text-ink-950 shadow-lg shadow-emerald-500/10
    hover:shadow-emerald-500/25 hover:brightness-110 disabled:from-slate-700 disabled:to-slate-700 disabled:text-slate-400
    disabled:shadow-none`,
  secondary: `border border-white/10 bg-white/[0.04] text-slate-100 hover:border-white/20 hover:bg-white/[0.08]
    disabled:text-slate-400`,
  ghost: 'text-emerald-300 hover:bg-white/[0.06] disabled:text-slate-400',
  danger: `bg-rose-500/90 text-white shadow-lg shadow-rose-500/20 hover:bg-rose-500 disabled:bg-slate-700
    disabled:text-slate-400 disabled:shadow-none`,
};

interface Props extends ButtonHTMLAttributes<HTMLButtonElement> {
  variant?: Variant;
  loading?: boolean;
  block?: boolean;
}

/** Botão com alvo de toque ≥ 44 px e estado de carregamento acessível. */
export function Button({ variant = 'primary', loading = false, block = false, className = '', children,
  disabled, ...rest }: Props) {
  return (
    <button
      {...rest}
      disabled={disabled || loading}
      aria-busy={loading || undefined}
      className={`inline-flex min-h-11 items-center justify-center gap-2 rounded-xl px-4 text-sm font-semibold
        transition-all duration-200 disabled:cursor-not-allowed ${styles[variant]} ${block ? 'w-full' : ''} ${className}`}
    >
      {loading && <span className="size-4 animate-spin rounded-full border-2 border-current border-t-transparent" aria-hidden />}
      {children}
    </button>
  );
}
