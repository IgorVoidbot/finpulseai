package com.finpulse.ingestion;

/** Arquivo de extrato malformado. {@code lineNumber} é 1-based (0 quando não se aplica). */
public class StatementParseException extends RuntimeException {

    private final int lineNumber;

    public StatementParseException(String message, int lineNumber) {
        super(lineNumber > 0 ? message + " (linha " + lineNumber + ")" : message);
        this.lineNumber = lineNumber;
    }

    public StatementParseException(String message) {
        this(message, 0);
    }

    public int lineNumber() {
        return lineNumber;
    }
}
