import type { Transaction, TransactionCategory } from '../api/types';
import { signOf } from './format';

/** Categorias que entram na projeção de gastos essenciais do Saldo Livre (PRD §4.1). */
export const ESSENTIAL_CATEGORIES: ReadonlySet<TransactionCategory> = new Set(['GROCERIES', 'MEALS', 'TRANSPORT', 'HEALTH']);

export function normalize(text: string): string {
  return text.normalize('NFD').replace(/\p{Diacritic}/gu, '').toLowerCase();
}

/**
 * Soma de valores decimais visíveis em centavos inteiros (BigInt): exata, sem ponto flutuante.
 * Só agrega para o resumo da tela; nenhum valor é enviado ao backend.
 */
export function sumCents(values: string[]): string {
  let total = 0n;
  for (const v of values) {
    const negative = v.startsWith('-');
    const [int = '0', frac = ''] = v.replace('-', '').split('.');
    const cents = BigInt(int) * 100n + BigInt((frac + '00').slice(0, 2));
    total += negative ? -cents : cents;
  }
  const negative = total < 0n;
  const abs = negative ? -total : total;
  return `${negative ? '-' : ''}${abs / 100n}.${String(abs % 100n).padStart(2, '0')}`;
}

export function summarize(items: Transaction[]) {
  const inflows = items.filter((t) => signOf(t.amount) > 0).map((t) => t.amount);
  const outflows = items.filter((t) => signOf(t.amount) < 0).map((t) => t.amount.replace('-', ''));
  return { count: items.length, inflows: sumCents(inflows), outflows: sumCents(outflows) };
}

