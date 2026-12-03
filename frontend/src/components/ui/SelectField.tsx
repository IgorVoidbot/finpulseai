import { type SelectHTMLAttributes, useId } from 'react';

interface Props extends SelectHTMLAttributes<HTMLSelectElement> {
  label: string;
  error?: string | undefined;
  options: { value: string; label: string }[];
}

export const SELECT_CLASS = `min-h-11 w-full rounded-xl border bg-white/[0.03] px-3 text-base text-slate-50 outline-none
  transition-colors focus:border-emerald-400/60 focus:ring-2 focus:ring-emerald-400/20`;

export function SelectField({ label, error, options, className = '', id, ...rest }: Props) {
  const autoId = useId();
  const selectId = id ?? autoId;
  return (
    <div className={className}>
      <label htmlFor={selectId} className="mb-1.5 block text-sm font-medium text-slate-300">{label}</label>
      <select id={selectId} aria-invalid={error ? true : undefined}
        className={`${SELECT_CLASS} ${error ? 'border-rose-400/70' : 'border-white/10'}`}
        {...rest}>
        {options.map((o) => <option key={o.value} value={o.value}>{o.label}</option>)}
      </select>
      {error && <p className="mt-1 text-sm text-rose-300">{error}</p>}
    </div>
  );
}
