package com.finpulse.transaction;

/**
 * Categorias de transação. As marcadas como essenciais alimentam o termo V (gastos variáveis essenciais)
 * do motor de Saldo Livre (PRD §4.1). O conjunto padrão pode ser ajustado pelo usuário em sprint futura.
 */
public enum TransactionCategory {
    INCOME(false),
    GROCERIES(true),
    MEALS(true),
    TRANSPORT(true),
    HEALTH(true),
    /** Contas fixas (luz, água, internet, aluguel...) — tratadas via recurring_bills, não via média. */
    BILLS(false),
    EDUCATION(false),
    LEISURE(false),
    SHOPPING(false),
    /** Pagamento de fatura: movimentação entre contas próprias, não é consumo. */
    CREDIT_CARD_PAYMENT(false),
    TRANSFER(false),
    INVESTMENT(false),
    OTHER(false),
    UNCATEGORIZED(false);

    private final boolean essentialByDefault;

    TransactionCategory(boolean essentialByDefault) {
        this.essentialByDefault = essentialByDefault;
    }

    public boolean isEssentialByDefault() {
        return essentialByDefault;
    }
}
