import type { InputHTMLAttributes } from 'react';
import { TextField } from './TextField';

interface Props extends Omit<InputHTMLAttributes<HTMLInputElement>, 'onChange' | 'value' | 'prefix'> {
  label: string;
  value: string;
  onChange: (text: string) => void;
  error?: string | undefined;
  hint?: string;
}

/** Campo de valor em reais: guarda o texto digitado; a conversão é feita por parseMoneyInput no envio. */
export function MoneyField({ label, value, onChange, error, hint, ...rest }: Props) {
  return (
    <TextField
      {...rest}
      label={label}
      prefix="R$"
      inputMode="decimal"
      autoComplete="off"
      placeholder="0,00"
      value={value}
      onChange={(e) => onChange(e.target.value)}
      error={error}
      hint={hint}
    />
  );
}
