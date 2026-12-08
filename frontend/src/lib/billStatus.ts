import type { Bill, SafeBalanceBreakdown } from '../api/types';

export type BillStatus = 'PAID' | 'PENDING' | 'OVERDUE' | 'NEXT_CYCLE' | 'ON_CARD' | 'INACTIVE';

export interface BillCycleStatus {
  status: BillStatus;
  /** Vencimento da ocorrência no ciclo atual (quando houver). */
  dueDate: string | null;
}

function pad(n: number): string {
  return String(n).padStart(2, '0');
}

/** Dia limitado ao fim do mês (31 em fevereiro → 28/29), como o BillReconciler do backend. */
function clampedDue(year: number, month1: number, dueDay: number): string {
  const lastDay = new Date(Date.UTC(year, month1, 0)).getUTCDate();
  return `${year}-${pad(month1)}-${pad(Math.min(dueDay, lastDay))}`;
}

/** Ocorrências da conta fixa entre o início do ciclo e o próximo salário (datas ISO; comparação de texto é segura). */
export function occurrencesInCycle(dueDay: number, cycleStart: string, nextPayday: string): string[] {
  const [sy, sm] = cycleStart.split('-').map(Number) as [number, number];
  const [ey, em] = nextPayday.split('-').map(Number) as [number, number];
  const out: string[] = [];
  for (let y = sy, m = sm; y < ey || (y === ey && m <= em); m === 12 ? (y++, m = 1) : m++) {
    const due = clampedDue(y, m, dueDay);
    if (due >= cycleStart && due <= nextPayday) out.push(due);
  }
  return out;
}

/**
 * Status de uma conta fixa no ciclo atual. O backend não devolve status por conta: ele lista no Saldo Livre só
 * as ocorrências ainda não pagas (com `overdue`). Então:
 * vencida = pendente com vencimento passado; pendente = listada; paga = tem ocorrência no ciclo mas já foi
 * conciliada (não está na lista); sem ocorrência no ciclo = próximo ciclo. Conta no cartão: "na fatura", salvo
 * quando o motor a lista como pendente porque nenhuma compra no cartão a comprova; aí `dueDate` é o vencimento da
 * fatura em que a cobrança cai.
 */
export function billCycleStatus(bill: Bill, cycle: Pick<SafeBalanceBreakdown, 'cycleStart' | 'nextPayday' | 'bills'>):
  BillCycleStatus {
  if (!bill.active) return { status: 'INACTIVE', dueDate: null };
  const pending = cycle.bills.filter((b) => b.billId === bill.id).sort((a, b) => a.dueDate.localeCompare(b.dueDate));
  // No cartão: "na fatura", salvo quando o Saldo Livre a conta como pendente (sem compra que a comprove, R-36).
  if (bill.paymentMethod === 'CREDIT_CARD' && !pending[0]) return { status: 'ON_CARD', dueDate: null };
  const overdue = pending.find((b) => b.overdue);
  if (overdue) return { status: 'OVERDUE', dueDate: overdue.dueDate };
  if (pending[0]) return { status: 'PENDING', dueDate: pending[0].dueDate };
  const occurrences = occurrencesInCycle(bill.dueDay, cycle.cycleStart, cycle.nextPayday);
  const last = occurrences[occurrences.length - 1];
  return last ? { status: 'PAID', dueDate: last } : { status: 'NEXT_CYCLE', dueDate: null };
}
