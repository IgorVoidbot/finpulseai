package com.finpulse.transaction;

/** Origem da categoria. {@link #MANUAL} nunca é sobrescrita por regras automáticas. */
public enum CategorySource {
    DEFAULT_RULE,
    USER_RULE,
    MANUAL,
    NONE
}
