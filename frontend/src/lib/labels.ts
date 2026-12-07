import type { AlertTone } from '../components/ui/Alert';
import type { AssetClass, EssentialItem, PlanRule, TransactionCategory, WarningCode } from '../api/types';

export const CATEGORY_LABELS: Record<TransactionCategory, string> = {
  INCOME: 'Renda', GROCERIES: 'Mercado', MEALS: 'Refeições', TRANSPORT: 'Transporte', HEALTH: 'Saúde',
  BILLS: 'Contas fixas', EDUCATION: 'Educação', LEISURE: 'Lazer', SHOPPING: 'Compras',
  CREDIT_CARD_PAYMENT: 'Pagamento de fatura', TRANSFER: 'Transferência', INVESTMENT: 'Investimento',
  OTHER: 'Outros', UNCATEGORIZED: 'Sem categoria',
};

export const BASIS_LABELS: Record<EssentialItem['basis'], string> = {
  HISTORY: 'média dos últimos 30 dias',
  PARTIAL_HISTORY: 'média do histórico disponível',
  ESTIMATE: 'sua estimativa',
  NO_DATA: 'sem dados',
};

export const ASSET_CLASS_LABELS: Record<AssetClass, string> = {
  RESERVE_LIQUID: 'Reserva de emergência', FIXED_INCOME: 'Renda fixa', EQUITY: 'Ações e ETFs', REIT: 'Fundos imobiliários',
};

/** Tom visual de cada aviso do motor de Saldo Livre. */
export const WARNING_TONES: Record<WarningCode, AlertTone> = {
  COMMITMENTS_EXCEED_BALANCE: 'danger',
  OVERDUE_BILL: 'danger',
  OVERDUE_INVOICE: 'danger',
  OPEN_INVOICE: 'warning',
  CARD_WITHOUT_RECENT_DATA: 'warning',
  CARD_BILL_WITHOUT_CARD: 'warning',
  STALE_BALANCE: 'warning',
  NO_CHECKING_ACCOUNT: 'warning',
  SHORT_HISTORY: 'info',
  PARTIAL_HISTORY: 'info',
  MISSING_ESTIMATE: 'info',
};

export const WARNING_TITLES: Record<WarningCode, string> = {
  COMMITMENTS_EXCEED_BALANCE: 'Rombo previsto até o salário',
  OVERDUE_BILL: 'Conta vencida',
  OVERDUE_INVOICE: 'Fatura vencida',
  OPEN_INVOICE: 'Fatura ainda aberta',
  CARD_WITHOUT_RECENT_DATA: 'Cartão sem dados recentes',
  CARD_BILL_WITHOUT_CARD: 'Conta no cartão sem cartão cadastrado',
  STALE_BALANCE: 'Saldo desatualizado',
  NO_CHECKING_ACCOUNT: 'Falta a conta corrente',
  SHORT_HISTORY: 'Pouco histórico',
  PARTIAL_HISTORY: 'Histórico parcial',
  MISSING_ESTIMATE: 'Estimativa ausente',
};

export const RULE_LABELS: Record<PlanRule, string> = {
  R0_BELOW_MINIMUM: 'Valor abaixo do mínimo para aportar hoje',
  R1_RESERVE_FIRST: 'Reserva de emergência primeiro',
  R2_TARGET_ALLOCATION: 'Diversificação pela sua alocação-alvo',
  R3_SECTOR_CAP: 'Limite de concentração por setor aplicado',
  R4_ACCUMULATING: 'Parte do valor está juntando para uma cota',
  R5_MAX_ASSETS: 'Limite de ativos por aporte atingido',
};

/**
 * Ordem de exibição: o mais grave primeiro; entre avisos de mesma gravidade, a ordem de declaração em
 * WARNING_TONES (do mais acionável para o menos).
 */
const SEVERITY: Record<AlertTone, number> = { danger: 0, warning: 1, info: 2, success: 3 };
const CODE_ORDER = Object.keys(WARNING_TONES) as WarningCode[];
export function bySeverity<T extends { code: WarningCode }>(a: T, b: T): number {
  return SEVERITY[WARNING_TONES[a.code]] - SEVERITY[WARNING_TONES[b.code]]
    || CODE_ORDER.indexOf(a.code) - CODE_ORDER.indexOf(b.code);
}
