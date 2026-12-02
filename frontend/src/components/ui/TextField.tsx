import { type InputHTMLAttributes, useId } from 'react';

interface Props extends InputHTMLAttributes<HTMLInputElement> {
  label: string;
  error?: string | undefined;
  hint?: string;
  prefix?: string;
}

export function TextField({ label, error, hint, prefix, className = '', id, ...rest }: Props) {
  const autoId = useId();
  const inputId = id ?? autoId;
  const describedBy = error ? `${inputId}-error` : hint ? `${inputId}-hint` : undefined;
  return (
    <div className={className}>
      <label htmlFor={inputId} className="mb-1 block text-sm font-medium text-slate-700">{label}</label>
      <div className={`flex min-h-11 items-center rounded-xl bg-white ring-1 focus-within:ring-2
        ${error ? 'ring-red-500 focus-within:ring-red-500' : 'ring-slate-300 focus-within:ring-brand-600'}`}>
        {prefix && <span className="pl-3 text-sm text-slate-500" aria-hidden>{prefix}</span>}
        <input
          id={inputId}
          aria-invalid={error ? true : undefined}
          aria-describedby={describedBy}
          className="w-full rounded-xl bg-transparent px-3 py-2 text-base text-slate-900 outline-none placeholder:text-slate-400"
          {...rest}
        />
      </div>
      {error ? (
        <p id={`${inputId}-error`} className="mt-1 text-sm text-red-600">{error}</p>
      ) : hint ? (
        <p id={`${inputId}-hint`} className="mt-1 text-xs text-slate-500">{hint}</p>
      ) : null}
    </div>
  );
}
