import type { Bill } from '../api/types';
import { billCycleStatus, occurrencesInCycle } from './billStatus';

const bill = (overrides: Partial<Bill> = {}): Bill => ({
  id: 'b1', name: 'Luz', amount: '150.00', dueDay: 20, paymentMethod: 'ACCOUNT', matchKeyword: null, active: true, ...overrides,
});
const cycle = { cycleStart: '2026-03-05', nextPayday: '2026-04-02', bills: [] };

describe('billCycleStatus', () => {
  it('vencida e pendente vêm da lista do Saldo Livre', () => {
    expect(billCycleStatus(bill(), { ...cycle, bills: [{ billId: 'b1', name: 'Luz', dueDate: '2026-03-20', amount: '150.00', overdue: true }] }))
      .toEqual({ status: 'OVERDUE', dueDate: '2026-03-20' });
    expect(billCycleStatus(bill(), { ...cycle, bills: [{ billId: 'b1', name: 'Luz', dueDate: '2026-03-20', amount: '150.00', overdue: false }] }))
      .toEqual({ status: 'PENDING', dueDate: '2026-03-20' });
  });
  it('paga quando há ocorrência no ciclo mas ela não está pendente', () => {
    expect(billCycleStatus(bill(), cycle)).toEqual({ status: 'PAID', dueDate: '2026-03-20' });
  });
  it('próximo ciclo quando o vencimento cai fora do ciclo; cartão e inativa à parte', () => {
    expect(billCycleStatus(bill({ dueDay: 3 }), { ...cycle, cycleStart: '2026-03-05', nextPayday: '2026-03-31' }).status).toBe('NEXT_CYCLE');
    expect(billCycleStatus(bill({ paymentMethod: 'CREDIT_CARD' }), cycle).status).toBe('ON_CARD');
    expect(billCycleStatus(bill({ active: false }), cycle).status).toBe('INACTIVE');
  });
  it('conta no cartão listada no Saldo Livre (cartão sem dados, R-36) aparece como pendente, não "no cartão"', () => {
    expect(billCycleStatus(bill({ paymentMethod: 'CREDIT_CARD' }),
      { ...cycle, bills: [{ billId: 'b1', name: 'Luz', dueDate: '2026-03-20', amount: '150.00', overdue: false }] }))
      .toEqual({ status: 'PENDING', dueDate: '2026-03-20' });
  });
  it('limita o dia ao fim do mês (31 em fevereiro) e atravessa a virada do ano', () => {
    expect(occurrencesInCycle(31, '2026-02-05', '2026-03-05')).toEqual(['2026-02-28']);
    expect(occurrencesInCycle(2, '2025-12-05', '2026-01-05')).toEqual(['2026-01-02']);
  });
});
