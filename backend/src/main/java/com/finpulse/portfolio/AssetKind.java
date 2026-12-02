package com.finpulse.portfolio;

/** Tipo de produto. Só ETF, ações e FIIs têm cotação e quantidade inteira. */
public enum AssetKind {
    TREASURY,
    CDB,
    ETF,
    STOCK,
    FII;

    public boolean isQuoted() {
        return this == ETF || this == STOCK || this == FII;
    }
}
