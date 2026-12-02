import { type SelectHTMLAttributes, useId } from 'react';

interface Props extends SelectHTMLAttributes<HTMLSelectElement> {
  label: string;
  error?: string | undefined;
  options: { value: string; label: string }[];
}

export function SelectField({ label, error, options, className = '', id, ...rest }: Props) {
  const autoId = useId();
  const selectId = id ?? autoId;
  return (
    <div className={className}>
      <label htmlFor={selectId} className="mb-1 block text-sm font-medium text-slate-700">{label}</label>
      <select id={selectId} aria-invalid={error ? true : undefined}
        className={`min-h-11 w-full rounded-xl bg-white px-3 text-base ring-1 ${error ? 'ring-red-500' : 'ring-slate-300'} focus:ring-2 focus:ring-brand-600`}
        {...rest}>
        {options.map((o) => <option key={o.value} value={o.value}>{o.label}</option>)}
      </select>
      {error && <p className="mt-1 text-sm text-red-600">{error}</p>}
    </div>
  );
}
