import type { SafeBalanceBreakdown } from '../api/types';

export function breakdown(overrides: Partial<SafeBalanceBreakdown> = {}): SafeBalanceBreakdown {
  return {
    today: '2026-03-10', nextPayday: '2026-04-02', cycleStart: '2026-03-05', daysRemaining: 23,
    availableBalance: '5000.00',
    balances: [{ accountId: 'a1', name: 'Corrente', balance: '5000.00', balanceAsOf: '2026-03-10' }],
    invoicesTotal: '800.00',
    invoices: [{ cardId: 'c1', cardName: 'Nubank', closingDate: '2026-03-03', dueDate: '2026-03-10', total: '800.00',
      paid: '0.00', pending: '800.00', open: false, overdue: false }],
    billsTotal: '150.00',
    bills: [{ billId: 'b1', name: 'Luz', dueDate: '2026-03-20', amount: '150.00', overdue: false }],
    essentialTotal: '1081.00',
    essentials: [
      { category: 'GROCERIES', dailyAverage: '30.00', days: 23, projected: '690.00', basis: 'HISTORY' },
      { category: 'MEALS', dailyAverage: '15.00', days: 23, projected: '345.00', basis: 'HISTORY' },
      { category: 'TRANSPORT', dailyAverage: '0.00', days: 23, projected: '0.00', basis: 'HISTORY' },
      { category: 'HEALTH', dailyAverage: '2.00', days: 23, projected: '46.00', basis: 'HISTORY' },
    ],
    safetyMargin: '203.10', safetyMarginBasis: 'PERCENT', totalCommitments: '2234.10', safeToInvest: '2765.90',
    warnings: [],
    ...overrides,
  };
}
