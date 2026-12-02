package com.finpulse.portfolio;

/** Classe de ativo usada pelo alocador (PRD §4.2). Renda variável = {@link #EQUITY} + {@link #REIT}. */
public enum AssetClass {
    /** Renda fixa de liquidez diária — destino da reserva de emergência (R1) e das sobras. */
    RESERVE_LIQUID,
    FIXED_INCOME,
    EQUITY,
    REIT;

    public boolean isVariableIncome() {
        return this == EQUITY || this == REIT;
    }
}
