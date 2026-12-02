package com.finpulse.categorization;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Extrai uma chave de estabelecimento de uma descrição normalizada, para aprender regras a partir de
 * correções do usuário. Ex.: "COMPRA CARTAO DEB PADARIA DO ZE 12 03" → "PADARIA DO ZE".
 */
public final class MerchantKeyExtractor {

    /** Tokens de ruído de extratos bancários brasileiros (meio de pagamento, verbos genéricos). */
    private static final Set<String> NOISE = Set.of(
            "COMPRA", "COMPRAS", "CARTAO", "CREDITO", "DEBITO", "DEB", "CRED", "ELO", "VISA", "MASTERCARD", "MASTER",
            "PIX", "ENVIADO", "RECEBIDO", "ENVIO", "TRANSF", "TRANSFERENCIA", "TED", "DOC", "PAG", "PAGTO",
            "PAGAMENTO", "AUT", "AUTOMATICO", "NO", "EM", "QRCODE", "QR", "CODE", "BOLETO", "TIT", "TITULO",
            "INT", "INTERNACIONAL", "NACIONAL", "APP", "ONLINE", "PARCELA", "PARC", "LTDA", "ME", "EIRELI", "SA");

    private static final int MAX_TOKENS = 3;
    private static final int MIN_LENGTH = 3;

    private MerchantKeyExtractor() {
    }

    public static Optional<String> extract(String normalizedDescription) {
        List<String> kept = new ArrayList<>();
        for (String token : normalizedDescription.split(" ")) {
            if (token.length() < 2 || NOISE.contains(token) || token.chars().anyMatch(Character::isDigit)) {
                continue;
            }
            kept.add(token);
            if (kept.size() == MAX_TOKENS) {
                break;
            }
        }
        String key = String.join(" ", kept);
        return key.length() >= MIN_LENGTH ? Optional.of(key) : Optional.empty();
    }
}
