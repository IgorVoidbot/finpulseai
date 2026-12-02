package com.finpulse.ingestion;

import com.finpulse.shared.text.TextNormalizer;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * Parser de CSV de extratos e faturas.
 *
 * <ul>
 *   <li>Delimitador detectado no cabeçalho ({@code ;}, {@code ,} ou TAB); campos com aspas e aspas duplicadas.</li>
 *   <li>Colunas identificadas pelo cabeçalho (aliases em português e inglês): data, descrição, valor e,
 *       opcionalmente, tipo D/C.</li>
 *   <li>Datas {@code dd/MM/yyyy}, {@code dd/MM/yy}, {@code yyyy-MM-dd}, {@code dd-MM-yyyy}.</li>
 *   <li>Linhas de saldo ("SALDO ANTERIOR", "SALDO DO DIA"...) e valores zero são ignorados.</li>
 * </ul>
 */
public final class CsvStatementParser {

    private static final Set<String> DATE_HEADERS = Set.of(
            "DATA", "DATE", "DT", "DATA LANCAMENTO", "DATA DE LANCAMENTO", "DATA DA COMPRA", "DATA MOVIMENTO",
            "DATA TRANSACAO");
    private static final Set<String> DESCRIPTION_HEADERS = Set.of(
            "DESCRICAO", "HISTORICO", "LANCAMENTO", "DESCRIPTION", "TITLE", "TITULO", "ESTABELECIMENTO", "MEMO",
            "DETALHES", "IDENTIFICADOR");
    private static final Set<String> AMOUNT_HEADERS = Set.of(
            "VALOR", "AMOUNT", "VALUE", "VALOR R", "VALOR RS", "VALOR EM R", "QUANTIA");
    private static final Set<String> TYPE_HEADERS = Set.of("TIPO", "D C", "DC", "NATUREZA", "CREDITO DEBITO");

    private static final List<DateTimeFormatter> DATE_FORMATS = List.of(
            DateTimeFormatter.ofPattern("dd/MM/uuuu").withResolverStyle(ResolverStyle.STRICT),
            DateTimeFormatter.ofPattern("uuuu-MM-dd").withResolverStyle(ResolverStyle.STRICT),
            DateTimeFormatter.ofPattern("dd-MM-uuuu").withResolverStyle(ResolverStyle.STRICT),
            DateTimeFormatter.ofPattern("dd/MM/uu").withResolverStyle(ResolverStyle.STRICT));

    private static final int MAX_DESCRIPTION = 500;

    private final int maxRows;

    public CsvStatementParser(int maxRows) {
        this.maxRows = maxRows;
    }

    /**
     * @param positiveIsExpense {@code true} para faturas de cartão em que compras vêm com valor positivo
     *                          (o sinal é invertido para a convenção interna: negativo = saída)
     */
    public ParsedStatement parse(String text, boolean positiveIsExpense) {
        String[] lines = text.split("\\r?\\n|\\r", -1);
        int headerIndex = firstNonBlank(lines);
        if (headerIndex < 0) {
            throw new StatementParseException("O arquivo CSV está vazio.");
        }
        char delimiter = detectDelimiter(lines[headerIndex]);
        List<String> header = splitLine(lines[headerIndex], delimiter, headerIndex + 1);
        Columns cols = mapColumns(header, headerIndex + 1);
        boolean decimalComma = delimiter != ',';

        List<ParsedStatement.Line> result = new ArrayList<>();
        for (int i = headerIndex + 1; i < lines.length; i++) {
            int lineNo = i + 1;
            if (lines[i].isBlank()) {
                continue;
            }
            List<String> fields = splitLine(lines[i], delimiter, lineNo);
            if (fields.size() <= cols.maxIndex()) {
                throw new StatementParseException("Linha com menos colunas que o cabeçalho", lineNo);
            }
            String description = fields.get(cols.description()).strip();
            if (TextNormalizer.normalize(description).startsWith("SALDO")) {
                continue;
            }
            LocalDate date = parseDate(fields.get(cols.date()).strip(), lineNo);
            BigDecimal amount;
            try {
                amount = AmountParser.parse(fields.get(cols.amount()), decimalComma);
            } catch (IllegalArgumentException e) {
                throw new StatementParseException("Valor inválido: '" + fields.get(cols.amount()).strip() + "'",
                        lineNo);
            }
            if (cols.type() >= 0) {
                amount = applyTypeColumn(amount, fields.get(cols.type()), lineNo);
            } else if (positiveIsExpense) {
                amount = amount.negate();
            }
            if (amount.signum() == 0) {
                continue;
            }
            if (description.isEmpty()) {
                throw new StatementParseException("Descrição vazia", lineNo);
            }
            if (description.length() > MAX_DESCRIPTION) {
                description = description.substring(0, MAX_DESCRIPTION);
            }
            result.add(new ParsedStatement.Line(date, amount, description, null, lineNo));
            if (result.size() > maxRows) {
                throw new StatementParseException("O arquivo excede o limite de " + maxRows + " transações.");
            }
        }
        return new ParsedStatement(result, null, null);
    }

    private record Columns(int date, int description, int amount, int type) {
        int maxIndex() {
            return Math.max(Math.max(date, description), Math.max(amount, type));
        }
    }

    private static Columns mapColumns(List<String> header, int lineNo) {
        int date = -1;
        int description = -1;
        int amount = -1;
        int type = -1;
        for (int i = 0; i < header.size(); i++) {
            String h = TextNormalizer.normalize(header.get(i));
            if (date < 0 && DATE_HEADERS.contains(h)) {
                date = i;
            } else if (description < 0 && DESCRIPTION_HEADERS.contains(h)) {
                description = i;
            } else if (amount < 0 && AMOUNT_HEADERS.contains(h)) {
                amount = i;
            } else if (type < 0 && TYPE_HEADERS.contains(h)) {
                type = i;
            }
        }
        List<String> missing = new ArrayList<>();
        if (date < 0) {
            missing.add("data");
        }
        if (description < 0) {
            missing.add("descrição");
        }
        if (amount < 0) {
            missing.add("valor");
        }
        if (!missing.isEmpty()) {
            throw new StatementParseException(
                    "Cabeçalho do CSV sem coluna(s): " + String.join(", ", missing)
                            + ". Esperado algo como: Data;Descrição;Valor", lineNo);
        }
        return new Columns(date, description, amount, type);
    }

    private static BigDecimal applyTypeColumn(BigDecimal amount, String rawType, int lineNo) {
        String t = TextNormalizer.normalize(rawType);
        BigDecimal magnitude = amount.abs();
        if (t.equals("D") || t.startsWith("DEB") || t.equals("SAIDA")) {
            return magnitude.negate();
        }
        if (t.equals("C") || t.startsWith("CRED") || t.equals("ENTRADA")) {
            return magnitude;
        }
        throw new StatementParseException("Tipo inválido (use D ou C): '" + rawType.strip() + "'", lineNo);
    }

    static LocalDate parseDate(String raw, int lineNo) {
        for (DateTimeFormatter f : DATE_FORMATS) {
            try {
                return LocalDate.parse(raw, f);
            } catch (DateTimeParseException ignored) {
                // tenta o próximo formato
            }
        }
        throw new StatementParseException("Data inválida: '" + raw + "'", lineNo);
    }

    private static int firstNonBlank(String[] lines) {
        for (int i = 0; i < lines.length; i++) {
            if (!lines[i].isBlank()) {
                return i;
            }
        }
        return -1;
    }

    static char detectDelimiter(String headerLine) {
        char[] candidates = {';', ',', '\t'};
        char best = ';';
        int bestCount = 0;
        for (char c : candidates) {
            int count = 0;
            boolean inQuotes = false;
            for (char ch : headerLine.toCharArray()) {
                if (ch == '"') {
                    inQuotes = !inQuotes;
                } else if (ch == c && !inQuotes) {
                    count++;
                }
            }
            if (count > bestCount) {
                best = c;
                bestCount = count;
            }
        }
        return best;
    }

    static List<String> splitLine(String line, char delimiter, int lineNo) {
        List<String> fields = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        boolean inQuotes = false;
        for (int i = 0; i < line.length(); i++) {
            char ch = line.charAt(i);
            if (inQuotes) {
                if (ch == '"') {
                    if (i + 1 < line.length() && line.charAt(i + 1) == '"') {
                        current.append('"');
                        i++;
                    } else {
                        inQuotes = false;
                    }
                } else {
                    current.append(ch);
                }
            } else if (ch == '"') {
                inQuotes = true;
            } else if (ch == delimiter) {
                fields.add(current.toString());
                current.setLength(0);
            } else {
                current.append(ch);
            }
        }
        if (inQuotes) {
            throw new StatementParseException("Aspas não fechadas", lineNo);
        }
        fields.add(current.toString());
        return fields;
    }
}
