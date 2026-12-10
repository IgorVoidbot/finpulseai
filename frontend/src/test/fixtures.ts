import type { ActionablePlan, PlanResponse, ProjectionResult, SafeBalanceBreakdown, TransactionCategory } from '../api/types';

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
      { category: 'GROCERIES', dailyAverage: '30.00', days: 23, projected: '690.00', basis: 'HISTORY', baseAmount: '900.00', baseDays: 30 },
      { category: 'MEALS', dailyAverage: '15.00', days: 23, projected: '345.00', basis: 'HISTORY', baseAmount: '450.00', baseDays: 30 },
      { category: 'TRANSPORT', dailyAverage: '0.00', days: 23, projected: '0.00', basis: 'HISTORY', baseAmount: '0.00', baseDays: 30 },
      { category: 'HEALTH', dailyAverage: '2.00', days: 23, projected: '46.00', basis: 'HISTORY', baseAmount: '60.00', baseDays: 30 },
    ],
    safetyMargin: '203.10', safetyMarginBasis: 'PERCENT', totalCommitments: '2234.10', safeToInvest: '2765.90',
    warnings: [], status: 'COMPUTED', reasons: [],
    ...overrides,
  };
}

const MISSING_LABEL: Partial<Record<TransactionCategory, string>> = {
  GROCERIES: 'mercado', MEALS: 'refeições', TRANSPORT: 'transporte', HEALTH: 'saúde',
};

/** Saldo Livre indeterminado (critério I3): as categorias dadas não têm histórico nem estimativa. */
export function indeterminate(missing: TransactionCategory[], overrides: Partial<SafeBalanceBreakdown> = {}): SafeBalanceBreakdown {
  const base = breakdown();
  return {
    ...base,
    essentials: base.essentials.map((e) => (missing.includes(e.category)
      ? { ...e, basis: 'NO_DATA', dailyAverage: null, projected: null, baseAmount: null }
      : { ...e, basis: 'ESTIMATE' })),
    essentialTotal: null, safetyMargin: null, safetyMarginBasis: null, totalCommitments: null, safeToInvest: null,
    status: 'INDETERMINATE',
    reasons: missing.map((category) => ({ code: 'ESSENTIAL_WITHOUT_DATA' as const, category,
      message: `Falta saber quanto você gasta por mês com ${MISSING_LABEL[category]}.` })),
    warnings: [
      { code: 'SHORT_HISTORY', message: 'Menos de 14 dias de histórico: usando as estimativas do seu cadastro.', amount: null },
      ...missing.map((category) => ({ code: 'MISSING_ESTIMATE' as const, amount: null,
        message: `Sem histórico nem estimativa para ${MISSING_LABEL[category]}. Informe uma estimativa no seu perfil.` })),
    ],
    ...overrides,
  };
}

/** Plano com o Saldo Livre indeterminado: sem plano, simulação nem mercado (PRD §12.2). */
export function indeterminatePlan(missing: TransactionCategory[]): PlanResponse {
  const b = indeterminate(missing);
  return {
    today: b.today,
    safeBalance: { safeToInvest: null, nextPayday: b.nextPayday, daysRemaining: b.daysRemaining, warnings: b.warnings,
      status: 'INDETERMINATE', reasons: b.reasons },
    plan: null, simulatedMonthlyContribution: null, projection: null, market: null, explanation: null,
    disclaimer: 'Conteúdo educacional.',
  };
}

export function projection(): ProjectionResult {
  const h = (months: number, invested: string, net: string, pess: string, base: string, opt: string) => ({
    months, redemptionDate: '2027-03-10', invested,
    checkingAccount: { nominal: invested, real: invested }, savings: { nominal: invested, real: invested },
    fixedIncome: { gross: net, incomeTax: '0.00', net, netReal: net },
    equityBeforeTax: { pessimistic: { nominal: pess, real: pess }, base: { nominal: base, real: base },
      optimistic: { nominal: opt, real: opt } },
  });
  return {
    assumptions: { fixedIncomeMonthly: '0.0116415611', savingsMonthly: '0.0050000000', savingsSelicRule: false,
      inflationMonthly: '0.0032737398', equityPessimisticNominalAnnual: '-0.0640000000',
      equityBaseNominalAnnual: '0.0816000000', equityOptimisticNominalAnnual: '0.1232000000',
      fixedIncomeRealAnnual: '0.0960000000' },
    horizons: [
      h(12, '1200.00', '1275.77', '1150.00', '1252.40', '1278.66'),
      h(36, '3600.00', '4346.91', '3300.00', '4072.14', '4327.98'),
      h(60, '6000.00', '8294.62', '5400.00', '7370.83', '8174.93'),
    ],
  };
}

export function plan(overrides: Partial<ActionablePlan> = {}): ActionablePlan {
  return {
    today: '2026-03-10',
    safeBalance: { safeToInvest: '300.00', nextPayday: '2026-04-02', daysRemaining: 23, warnings: [],
      status: 'COMPUTED', reasons: [] },
    plan: {
      amount: '300.00', rules: ['R1_RESERVE_FIRST', 'R2_TARGET_ALLOCATION', 'R5_MAX_ASSETS'],
      items: [
        { ticker: 'TESOURO-SELIC', name: 'Tesouro Selic', description: 'Título público com liquidez diária.',
          assetClass: 'RESERVE_LIQUID', sector: 'GOVERNMENT', amount: '100.00', quantity: null, unitPrice: null, priceStale: false },
        { ticker: 'TESOURO-IPCA', name: 'Tesouro IPCA+', description: 'Protege da inflação.',
          assetClass: 'FIXED_INCOME', sector: 'GOVERNMENT', amount: '120.00', quantity: null, unitPrice: null, priceStale: false },
        { ticker: 'ITUB4', name: 'Itaú Unibanco PN', description: 'Banco.', assetClass: 'EQUITY', sector: 'FINANCIAL',
          amount: '35.00', quantity: '1', unitPrice: '35.00', priceStale: true },
      ],
      leftover: '45.00', leftoverTicker: 'TESOURO-SELIC', accumulatingFor: ['KNRI11'],
      reserveTarget: '2700.00', reserveBalance: '2600.00', reserveGapAfter: '0.00', essentialMonthly: '900.00',
    },
    simulatedMonthlyContribution: '300.00',
    projection: projection(),
    market: {
      indicators: {
        selic: { code: 'SELIC_ANNUAL', value: '0.15000000', referenceDate: '2026-03-10', stale: false },
        cdi: { code: 'CDI_ANNUAL', value: '0.14899981', referenceDate: '2026-03-09', stale: false },
        ipca12m: { code: 'IPCA_12M', value: '0.04900000', referenceDate: '2026-02-01', stale: false },
      },
      staleQuotes: ['ITUB4'], unavailableQuotes: [], warning: null,
    },
    explanation: {
      source: 'TEMPLATE',
      blocks: [
        { kind: 'WHY', title: 'Por que este plano?', paragraphs: [
          'Este aporte completa a sua reserva de emergência, cuja meta é de R$ 2.700,00 (3 meses de gastos essenciais).',
          'Para manter o plano simples, cada aporte usa no máximo 3 ativos.',
        ] },
        { kind: 'ITEMS', title: 'O que cada item faz na prática?', paragraphs: [
          'R$ 100,00 em Tesouro Selic (TESOURO-SELIC, exemplo): renda fixa com liquidez diária.',
        ] },
        { kind: 'RISKS', title: 'Riscos e liquidez', paragraphs: [
          'Ações, ETFs e fundos imobiliários oscilam: em alguns meses a carteira pode valer menos do que você investiu.',
        ] },
      ],
    },
    disclaimer: 'Conteúdo educacional. Não é recomendação de investimento.',
    ...overrides,
  };
}

/**
 * Plano cujo resumo de Saldo Livre bate com este (valor, data e estado). Os itens e o valor do plano continuam os de
 * plan(), coerentes entre si: só o resumo é ajustado, que é o que o Início compara.
 */
export function planFor(b: SafeBalanceBreakdown, overrides: Partial<ActionablePlan> = {}): ActionablePlan {
  const base = plan();
  return {
    ...base,
    today: b.today,
    safeBalance: { ...base.safeBalance, safeToInvest: b.safeToInvest, nextPayday: b.nextPayday,
      daysRemaining: b.daysRemaining, status: b.status, reasons: b.reasons },
    ...overrides,
  };
}
