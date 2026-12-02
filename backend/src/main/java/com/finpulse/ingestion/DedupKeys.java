package com.finpulse.ingestion;

import com.finpulse.shared.text.TextNormalizer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;

/**
 * Gera chaves de deduplicação por conta (PRD §11).
 *
 * <ul>
 *   <li>Com identificador do banco (FITID): {@code "OFX:<FITID>"}.</li>
 *   <li>Sem identificador: {@code "HASH:" + sha256(data|valor|descrição normalizada|ordinal)}, em que o ordinal
 *       conta ocorrências idênticas dentro do mesmo arquivo. Assim, duas compras iguais legítimas no mesmo dia
 *       geram chaves distintas, mas reimportar o mesmo arquivo (ou um arquivo sobreposto) gera as mesmas chaves.</li>
 * </ul>
 * Limitação conhecida: a mesma transação importada uma vez por CSV e outra por OFX gera chaves diferentes.
 */
public final class DedupKeys {

    private static final int MAX_KEY = 300;

    private DedupKeys() {
    }

    /** Chaves na mesma ordem das linhas recebidas. */
    public static List<String> generate(List<ParsedStatement.Line> lines) {
        Map<String, Integer> occurrences = new HashMap<>();
        List<String> keys = new ArrayList<>(lines.size());
        for (ParsedStatement.Line line : lines) {
            if (line.externalId() != null) {
                String key = "OFX:" + line.externalId();
                keys.add(key.length() > MAX_KEY ? "OFX:" + sha256(line.externalId()) : key);
                continue;
            }
            String base = line.date() + "|" + line.amount().toPlainString() + "|"
                    + TextNormalizer.normalize(line.description());
            int ordinal = occurrences.merge(base, 1, Integer::sum) - 1;
            keys.add("HASH:" + sha256(base + "|" + ordinal));
        }
        return keys;
    }

    private static String sha256(String input) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(md.digest(input.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
