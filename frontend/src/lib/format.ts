/**
 * Formatação para exibição. REGRA (PRD §6.2.1): o front não faz cálculo financeiro. Valores chegam do backend
 * como strings decimais ("1234.56") e são passados como string ao Intl.NumberFormat, que os formata como
 * decimal exato (sem converter para ponto flutuante).
 */
const brl = new Intl.NumberFormat('pt-BR', { style: 'currency', currency: 'BRL' });
const percent = new Intl.NumberFormat('pt-BR', { style: 'percent', minimumFractionDigits: 0, maximumFractionDigits: 2 });
const dateFmt = new Intl.DateTimeFormat('pt-BR', { day: '2-digit', month: '2-digit', year: 'numeric', timeZone: 'UTC' });
const shortDateFmt = new Intl.DateTimeFormat('pt-BR', { day: '2-digit', month: 'short', timeZone: 'UTC' });

/** Valor decimal canônico vindo da API ("-1234.56"). */
export type DecimalString = string;

const DECIMAL = /^-?\d+(\.\d+)?$/;

function asIntlDecimal(value: DecimalString): Intl.StringNumericLiteral {
  if (!DECIMAL.test(value)) {
    throw new Error(`valor decimal inválido: ${value}`);
  }
  return value as Intl.StringNumericLiteral;
}

/** "1234.5" → "R$ 1.234,50" (espaço não separável normalizado para espaço comum). */
export function formatBRL(value: DecimalString | null | undefined): string {
  if (value == null || value === '') return '—';
  return brl.format(asIntlDecimal(value)).replace(/\u00a0/g, ' ');
}

/** Fração "0.14899981" → "14,9%". */
export function formatPercent(fraction: DecimalString | null | undefined): string {
  if (fraction == null || fraction === '') return '—';
  return percent.format(asIntlDecimal(fraction));
}

/** Sinal de um decimal sem convertê-lo em número. */
export function signOf(value: DecimalString): -1 | 0 | 1 {
  if (/^-0*(\.0*)?$/.test(value) || /^0*(\.0*)?$/.test(value)) return 0;
  return value.startsWith('-') ? -1 : 1;
}

/** "2026-03-10" → "10/03/2026". Datas da API são ISO sem fuso (dia civil). */
export function formatDate(iso: string): string {
  return dateFmt.format(new Date(`${iso}T00:00:00Z`));
}

/** "2026-03-10" → "10 de mar." */
export function formatShortDate(iso: string): string {
  return shortDateFmt.format(new Date(`${iso}T00:00:00Z`));
}

const axisFmt = new Intl.NumberFormat('pt-BR', { notation: 'compact', maximumFractionDigits: 2 });

/**
 * Rótulo do eixo de valores do gráfico ("500", "1,5 mil", "1,25 mi"). Só geometria: o número é a marca escolhida
 * pelo Recharts, não um valor do backend. Duas casas bastam para as marcas "redondas" (passos 1, 2, 2,5 e 5 × 10ⁿ)
 * não se repetirem.
 */
export function formatAxisValue(value: number): string {
  return axisFmt.format(value);
}
