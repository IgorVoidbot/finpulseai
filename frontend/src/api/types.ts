/** Contratos da API (espelham os records do backend). Valores monetários e taxas: strings decimais. */
import type { DecimalString } from '../lib/format';

export interface TokenResponse { accessToken: string; tokenType: string; expiresIn: number }

export interface Profile {
  netSalary: DecimalString | null;
  payday: number | null;
  estimateGroceriesMonthly: DecimalString | null;
  estimateMealsMonthly: DecimalString | null;
  estimateTransportMonthly: DecimalString | null;
  estimateHealthMonthly: DecimalString | null;
  reserveMonths: number;
  safetyFloor: DecimalString;
  safetyPercent: DecimalString;
  minContribution: DecimalString;
  targetFixedIncome: DecimalString;
  targetEquity: DecimalString;
  targetReits: DecimalString;
  onboardingComplete: boolean;
}

export interface UpdateProfile {
  netSalary: DecimalString;
  payday: number;
  estimateGroceriesMonthly?: DecimalString | null;
  estimateMealsMonthly?: DecimalString | null;
  estimateTransportMonthly?: DecimalString | null;
  estimateHealthMonthly?: DecimalString | null;
  reserveMonths?: number;
  safetyFloor?: DecimalString | null;
  safetyPercent?: DecimalString | null;
  minContribution?: DecimalString | null;
  /** Alocação-alvo: as três (frações que somam 1) ou nenhuma. */
  targetFixedIncome?: DecimalString | null;
  targetEquity?: DecimalString | null;
  targetReits?: DecimalString | null;
}

export type AccountType = 'CHECKING' | 'RESERVE' | 'CREDIT_CARD' | 'INVESTMENT';

export interface Account {
  id: string;
  name: string;
  type: AccountType;
  balance: DecimalString;
  balanceUpdatedAt: string;
  closingDay: number | null;
  dueDay: number | null;
  /** Versão da conta (S7-12): confirmar o saldo exige a versão lida; se mudou, o servidor responde 409. */
  version: number;
}

export interface CreateAccount {
  name: string;
  type: AccountType;
  balance?: DecimalString;
  closingDay?: number;
  dueDay?: number;
}

export type WarningCode =
  | 'NO_CHECKING_ACCOUNT' | 'STALE_BALANCE' | 'SHORT_HISTORY' | 'PARTIAL_HISTORY' | 'MISSING_ESTIMATE'
  | 'OVERDUE_BILL' | 'OVERDUE_INVOICE' | 'OPEN_INVOICE' | 'COMMITMENTS_EXCEED_BALANCE' | 'CARD_WITHOUT_RECENT_DATA'
  | 'CARD_BILL_WITHOUT_CARD';

export interface Warning { code: WarningCode; message: string; amount: DecimalString | null }

export type TransactionCategory =
  | 'INCOME' | 'GROCERIES' | 'MEALS' | 'TRANSPORT' | 'HEALTH' | 'BILLS' | 'EDUCATION' | 'LEISURE' | 'SHOPPING'
  | 'CREDIT_CARD_PAYMENT' | 'TRANSFER' | 'INVESTMENT' | 'OTHER' | 'UNCATEGORIZED';

export interface CardInvoice {
  cardId: string; cardName: string; closingDate: string; dueDate: string;
  total: DecimalString; paid: DecimalString; pending: DecimalString; open: boolean; overdue: boolean;
}

export interface PendingBill { billId: string; name: string; dueDate: string; amount: DecimalString; overdue: boolean }

export interface EssentialItem {
  category: TransactionCategory; dailyAverage: DecimalString; days: number; projected: DecimalString;
  basis: 'HISTORY' | 'PARTIAL_HISTORY' | 'ESTIMATE' | 'NO_DATA';
  /** D-07: projected = baseAmount × days ÷ baseDays, arredondado só no total. dailyAverage é só informativa. */
  baseAmount: DecimalString; baseDays: number;
}

export interface SafeBalanceBreakdown {
  today: string; nextPayday: string; cycleStart: string; daysRemaining: number;
  availableBalance: DecimalString;
  balances: { accountId: string; name: string; balance: DecimalString; balanceAsOf: string }[];
  invoicesTotal: DecimalString; invoices: CardInvoice[];
  billsTotal: DecimalString; bills: PendingBill[];
  essentialTotal: DecimalString; essentials: EssentialItem[];
  safetyMargin: DecimalString; safetyMarginBasis: 'FLOOR' | 'PERCENT';
  totalCommitments: DecimalString; safeToInvest: DecimalString;
  warnings: Warning[];
}

export type AssetClass = 'RESERVE_LIQUID' | 'FIXED_INCOME' | 'EQUITY' | 'REIT';
export type PlanRule =
  | 'R0_BELOW_MINIMUM' | 'R1_RESERVE_FIRST' | 'R2_TARGET_ALLOCATION' | 'R3_SECTOR_CAP' | 'R4_ACCUMULATING'
  | 'R5_MAX_ASSETS';

export interface PlanItem {
  ticker: string; name: string; description: string; assetClass: AssetClass; sector: string;
  amount: DecimalString; quantity: DecimalString | null; unitPrice: DecimalString | null; priceStale: boolean;
}

export interface PlanView {
  amount: DecimalString; rules: PlanRule[]; items: PlanItem[]; leftover: DecimalString;
  leftoverTicker: string | null; accumulatingFor: string[]; reserveTarget: DecimalString;
  reserveBalance: DecimalString; reserveGapAfter: DecimalString; essentialMonthly: DecimalString;
}

export interface Indicator { code: string; value: DecimalString; referenceDate: string; stale: boolean }

export interface MarketInfo {
  indicators: { selic: Indicator; cdi: Indicator; ipca12m: Indicator } | null;
  staleQuotes: string[]; unavailableQuotes: string[]; warning: string | null;
}

export interface Money2 { nominal: DecimalString; real: DecimalString }

export interface Horizon {
  months: number; redemptionDate: string; invested: DecimalString;
  checkingAccount: Money2; savings: Money2;
  fixedIncome: { gross: DecimalString; incomeTax: DecimalString; net: DecimalString; netReal: DecimalString };
  equityBeforeTax: { pessimistic: Money2; base: Money2; optimistic: Money2 };
}

export interface ProjectionResult {
  assumptions: {
    fixedIncomeMonthly: DecimalString; savingsMonthly: DecimalString; savingsSelicRule: boolean;
    inflationMonthly: DecimalString; equityPessimisticNominalAnnual: DecimalString;
    equityBaseNominalAnnual: DecimalString; equityOptimisticNominalAnnual: DecimalString;
    fixedIncomeRealAnnual: DecimalString;
  };
  horizons: Horizon[];
}

export type ExplanationBlockKind = 'WHY' | 'ITEMS' | 'RISKS';

export interface ExplanationBlock { kind: ExplanationBlockKind; title: string; paragraphs: string[] }

export interface Explanation { blocks: ExplanationBlock[]; source: 'TEMPLATE' | 'LLM' }

export interface PlanResponse {
  today: string;
  safeBalance: { safeToInvest: DecimalString; nextPayday: string; daysRemaining: number; warnings: Warning[] };
  plan: PlanView;
  simulatedMonthlyContribution: DecimalString;
  projection: ProjectionResult | null;
  market: MarketInfo;
  explanation: Explanation | null;
  disclaimer: string;
}

export interface Transaction {
  id: string; accountId: string; occurredOn: string; amount: DecimalString; description: string;
  category: TransactionCategory; categorySource: 'DEFAULT_RULE' | 'USER_RULE' | 'MANUAL' | 'NONE';
  source: 'MANUAL' | 'CSV' | 'OFX';
}

export interface Page<T> { content: T[]; page: number; size: number; totalElements: number; totalPages: number }

export interface ImportResult {
  batchId: string; format: 'CSV' | 'OFX'; imported: number; duplicates: number; uncategorized: number;
  balanceUpdated: boolean;
}

export interface ContributionItemRequest {
  ticker: string; amount?: DecimalString; quantity?: DecimalString; unitPrice?: DecimalString;
}

export type PaymentMethod = 'ACCOUNT' | 'CREDIT_CARD';

/** Conta fixa recorrente (GET/POST/PUT /bills). O status do ciclo vem do Saldo Livre, não deste recurso. */
export interface Bill {
  id: string;
  name: string;
  amount: DecimalString;
  dueDay: number;
  paymentMethod: PaymentMethod;
  matchKeyword: string | null;
  active: boolean;
}

export interface BillRequest {
  name: string;
  amount: DecimalString;
  dueDay: number;
  paymentMethod: PaymentMethod;
  matchKeyword?: string | null;
  active?: boolean;
}
