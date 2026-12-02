package com.finpulse.account;

/**
 * Tipo de conta. Só {@link #CHECKING} entra no saldo disponível do motor de Saldo Livre;
 * {@link #RESERVE} representa a reserva de emergência e nunca é "liberada" (PRD §4.1).
 */
public enum AccountType {
    CHECKING,
    RESERVE,
    CREDIT_CARD,
    INVESTMENT
}
