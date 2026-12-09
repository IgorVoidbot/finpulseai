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

/**
 * Resumo da tela. Com um cartão cadastrado, pagamento de fatura (CREDIT_CARD_PAYMENT) fica fora de entradas e saídas:
 * é movimento entre as contas do próprio usuário, e o gasto são as compras do cartão (mesmo critério do
 * CardInvoiceCalculator). Sem cartão cadastrado, o pagamento é o único registro do gasto e continua como saída.
 * Com {@code hasCard} desconhecido ({@code null}: contas ainda não carregadas ou indisponíveis), um pagamento de fatura
 * na lista torna Entradas e Saídas indeterminadas ({@code null}): qualquer número seria um palpite (PRD §12.2).
 */
export function summarize(items: Transaction[], hasCard: boolean | null) {
  if (hasCard === null && items.some((t) => t.category === 'CREDIT_CARD_PAYMENT')) {
    return { count: items.length, inflows: null, outflows: null, billPayments: 0 };
  }
  const counted = hasCard ? items.filter((t) => t.category !== 'CREDIT_CARD_PAYMENT') : items;
  const inflows = counted.filter((t) => signOf(t.amount) > 0).map((t) => t.amount);
  const outflows = counted.filter((t) => signOf(t.amount) < 0).map((t) => t.amount.replace('-', ''));
  return { count: items.length, inflows: sumCents(inflows), outflows: sumCents(outflows),
    billPayments: items.length - counted.length };
}

