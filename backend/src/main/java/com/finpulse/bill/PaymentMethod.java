package com.finpulse.bill;

/** Como a conta fixa é paga. {@link #CREDIT_CARD} não entra no termo C do Saldo Livre (já está na fatura). */
public enum PaymentMethod {
    ACCOUNT,
    CREDIT_CARD
}
