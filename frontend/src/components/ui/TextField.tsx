import { type InputHTMLAttributes, useId } from 'react';

interface Props extends InputHTMLAttributes<HTMLInputElement> {
  label: string;
  error?: string | undefined;
  hint?: string | undefined;
  prefix?: string;
}

export const FIELD_BOX = `flex min-h-11 items-center rounded-xl border bg-white/[0.03] transition-colors
  focus-within:border-emerald-400/60 focus-within:bg-white/[0.05] focus-within:ring-2 focus-within:ring-emerald-400/20`;

export function TextField({ label, error, hint, prefix, className = '', id, ...rest }: Props) {
  const autoId = useId();
  const inputId = id ?? autoId;
  const describedBy = error ? `${inputId}-error` : hint ? `${inputId}-hint` : undefined;
  return (
    <div className={className}>
      <label htmlFor={inputId} className="mb-1.5 block text-sm font-medium text-slate-300">{label}</label>
      <div className={`${FIELD_BOX} ${error ? 'border-rose-400/70' : 'border-white/10'}`}>
        {prefix && <span className="pl-3 text-sm text-slate-400" aria-hidden>{prefix}</span>}
        <input
          id={inputId}
          aria-invalid={error ? true : undefined}
          aria-describedby={describedBy}
          className="w-full rounded-xl bg-transparent px-3 py-2 text-base text-slate-50 outline-none placeholder:text-slate-400"
          {...rest}
        />
      </div>
      {error ? (
        <p id={`${inputId}-error`} className="mt-1 text-sm text-rose-300">{error}</p>
      ) : hint ? (
        <p id={`${inputId}-hint`} className="mt-1 text-xs text-slate-400">{hint}</p>
      ) : null}
    </div>
  );
}
