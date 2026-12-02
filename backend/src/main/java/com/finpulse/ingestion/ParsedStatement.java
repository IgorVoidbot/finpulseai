package com.finpulse.ingestion;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;

/**
 * Resultado de um parser de extrato.
 *
 * @param transactions  transações na ordem do arquivo
 * @param ledgerBalance saldo informado pelo banco (só OFX), ou {@code null}
 * @param balanceAsOf   data de referência do saldo, ou {@code null}
 */
public record ParsedStatement(List<Line> transactions, BigDecimal ledgerBalance, LocalDate balanceAsOf) {

    public ParsedStatement {
        transactions = List.copyOf(transactions);
    }

    /**
     * Uma transação lida do arquivo.
     *
     * @param amount     valor assinado e normalizado (escala 2): negativo = saída
     * @param externalId identificador do banco (FITID do OFX), ou {@code null}
     * @param lineNumber linha de origem no arquivo, para mensagens de erro
     */
    public record Line(java.time.LocalDate date, BigDecimal amount, String description, String externalId,
            int lineNumber) {
        public Line {
            Objects.requireNonNull(date);
            Objects.requireNonNull(amount);
            Objects.requireNonNull(description);
        }
    }
}
