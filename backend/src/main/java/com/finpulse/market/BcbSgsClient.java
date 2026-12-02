package com.finpulse.market;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.List;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/**
 * Cliente da API SGS do Banco Central. Sempre envia {@code dataInicial}/{@code dataFinal} (exigidos pelo BCB
 * para séries diárias). Resposta: {@code [{"data":"dd/MM/yyyy","valor":"15.00"}]} — valor como texto, sem float.
 */
public class BcbSgsClient {

    public static final int SELIC_TARGET = 432;
    public static final int CDI_DAILY = 12;
    public static final int IPCA_MONTHLY = 433;

    private static final DateTimeFormatter BR = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    public record Point(LocalDate date, BigDecimal value) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record RawPoint(String data, String valor) {
    }

    private final RestClient http;

    public BcbSgsClient(RestClient http) {
        this.http = http;
    }

    /** Pontos da série no intervalo, em ordem cronológica. Lança {@link MarketDataUnavailableException}. */
    public List<Point> fetch(int series, LocalDate from, LocalDate to) {
        List<RawPoint> raw;
        try {
            raw = http.get()
                    .uri(u -> u.path("/dados/serie/bcdata.sgs.{series}/dados")
                            .queryParam("formato", "json")
                            .queryParam("dataInicial", from.format(BR))
                            .queryParam("dataFinal", to.format(BR))
                            .build(series))
                    .retrieve()
                    .body(new ParameterizedTypeReference<List<RawPoint>>() { });
        } catch (RestClientException e) {
            throw new MarketDataUnavailableException("BCB SGS " + series + " indisponível: " + e.getClass().getSimpleName());
        }
        if (raw == null || raw.isEmpty()) {
            throw new MarketDataUnavailableException("BCB SGS " + series + " sem dados no período");
        }
        try {
            return raw.stream()
                    .map(p -> new Point(LocalDate.parse(p.data(), BR), new BigDecimal(p.valor().trim())))
                    .sorted(Comparator.comparing(Point::date))
                    .toList();
        } catch (RuntimeException e) {
            throw new MarketDataUnavailableException("BCB SGS " + series + " com formato inesperado");
        }
    }
}
