package com.finpulse.ingestion;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Parser de OFX 1.x (SGML, elementos-folha sem fechamento) e 2.x (XML). Lê {@code <STMTTRN>} de extratos de
 * conta ({@code BANKMSGSRSV1}) e de cartão ({@code CREDITCARDMSGSRSV1}) e o saldo {@code <LEDGERBAL>}.
 */
public final class OfxStatementParser {

    private static final Pattern TRANSACTION_BLOCK =
            Pattern.compile("<STMTTRN>(.*?)</STMTTRN>", Pattern.CASE_INSENSITIVE | Pattern.DOTALL);
    private static final Pattern LEDGER_BLOCK =
            Pattern.compile("<LEDGERBAL>(.*?)</LEDGERBAL>", Pattern.CASE_INSENSITIVE | Pattern.DOTALL);
    /** Elemento-folha: {@code <TAG>valor} até o próximo '<' ou quebra de linha. */
    private static final Pattern LEAF = Pattern.compile("<([A-Za-z0-9.]+)>([^<\\r\\n]*)");
    private static final DateTimeFormatter OFX_DATE =
            DateTimeFormatter.ofPattern("uuuuMMdd").withResolverStyle(ResolverStyle.STRICT);
    private static final int MAX_DESCRIPTION = 500;

    private final int maxRows;

    public OfxStatementParser(int maxRows) {
        this.maxRows = maxRows;
    }

    public ParsedStatement parse(String text) {
        String upper = text.toUpperCase(Locale.ROOT);
        if (!upper.contains("<OFX>")) {
            throw new StatementParseException("O arquivo não parece ser um OFX (tag <OFX> ausente).");
        }
        List<ParsedStatement.Line> lines = new ArrayList<>();
        Matcher block = TRANSACTION_BLOCK.matcher(text);
        while (block.find()) {
            int lineNo = lineNumberAt(text, block.start());
            Map<String, String> f = leaves(block.group(1));
            LocalDate date = parseOfxDate(f.get("DTPOSTED"), lineNo);
            BigDecimal amount;
            try {
                amount = AmountParser.parse(f.get("TRNAMT"), false);
            } catch (IllegalArgumentException e) {
                throw new StatementParseException("TRNAMT inválido: '" + f.get("TRNAMT") + "'", lineNo);
            }
            if (amount.signum() == 0) {
                continue;
            }
            String description = description(f.get("NAME"), f.get("MEMO"));
            if (description.isEmpty()) {
                description = "(sem descrição)";
            }
            String fitId = blankToNull(f.get("FITID"));
            lines.add(new ParsedStatement.Line(date, amount, description, fitId, lineNo));
            if (lines.size() > maxRows) {
                throw new StatementParseException("O arquivo excede o limite de " + maxRows + " transações.");
            }
        }

        BigDecimal ledgerBalance = null;
        LocalDate balanceAsOf = null;
        Matcher ledger = LEDGER_BLOCK.matcher(text);
        if (ledger.find()) {
            Map<String, String> f = leaves(ledger.group(1));
            int lineNo = lineNumberAt(text, ledger.start());
            if (f.get("BALAMT") != null) {
                try {
                    ledgerBalance = AmountParser.parse(f.get("BALAMT"), false);
                } catch (IllegalArgumentException e) {
                    throw new StatementParseException("BALAMT inválido: '" + f.get("BALAMT") + "'", lineNo);
                }
                balanceAsOf = f.get("DTASOF") == null ? null : parseOfxDate(f.get("DTASOF"), lineNo);
            }
        }
        return new ParsedStatement(lines, ledgerBalance, balanceAsOf);
    }

    private static Map<String, String> leaves(String block) {
        Map<String, String> fields = new HashMap<>();
        Matcher m = LEAF.matcher(block);
        while (m.find()) {
            String value = m.group(2).strip();
            if (!value.isEmpty()) {
                fields.putIfAbsent(m.group(1).toUpperCase(Locale.ROOT), unescape(value));
            }
        }
        return fields;
    }

    /** Datas OFX: {@code YYYYMMDD[HHMMSS[.XXX]][[-3:BRT]]}; usamos só a parte de data. */
    static LocalDate parseOfxDate(String raw, int lineNo) {
        if (raw == null || raw.length() < 8) {
            throw new StatementParseException("Data OFX ausente ou inválida: '" + raw + "'", lineNo);
        }
        try {
            return LocalDate.parse(raw.substring(0, 8), OFX_DATE);
        } catch (DateTimeParseException e) {
            throw new StatementParseException("Data OFX inválida: '" + raw + "'", lineNo);
        }
    }

    private static String description(String name, String memo) {
        String n = name == null ? "" : name.strip();
        String m = memo == null ? "" : memo.strip();
        String d;
        if (n.isEmpty()) {
            d = m;
        } else if (m.isEmpty() || m.equalsIgnoreCase(n) || m.toUpperCase(Locale.ROOT).contains(n.toUpperCase(Locale.ROOT))) {
            d = m.isEmpty() ? n : m;
        } else {
            d = n + " - " + m;
        }
        return d.length() > MAX_DESCRIPTION ? d.substring(0, MAX_DESCRIPTION) : d;
    }

    private static String unescape(String v) {
        return v.replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"").replace("&apos;", "'")
                .replace("&amp;", "&");
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.strip();
    }

    private static int lineNumberAt(String text, int index) {
        int line = 1;
        for (int i = 0; i < index; i++) {
            if (text.charAt(i) == '\n') {
                line++;
            }
        }
        return line;
    }
}
