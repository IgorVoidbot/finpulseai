package com.finpulse.market;

/** Fonte externa indisponível e nenhum valor anterior persistido (HTTP 503). */
public class MarketDataUnavailableException extends RuntimeException {

    public MarketDataUnavailableException(String message) {
        super(message);
    }
}
