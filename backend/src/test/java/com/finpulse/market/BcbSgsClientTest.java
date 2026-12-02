package com.finpulse.market;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.queryParam;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.time.LocalDate;
import org.hamcrest.Matchers;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

class BcbSgsClientTest {

    private MockRestServiceServer server;
    private BcbSgsClient client;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder().baseUrl("https://api.bcb.gov.br");
        server = MockRestServiceServer.bindTo(builder).build();
        client = new BcbSgsClient(builder.build());
    }

    @Test
    void sendsDateRangeAndParsesValuesAsDecimalText() {
        server.expect(requestTo(Matchers.startsWith("https://api.bcb.gov.br/dados/serie/bcdata.sgs.12/dados")))
                .andExpect(method(HttpMethod.GET))
                .andExpect(queryParam("formato", "json"))
                .andExpect(queryParam("dataInicial", "25/02/2026"))
                .andExpect(queryParam("dataFinal", "10/03/2026"))
                .andRespond(withSuccess("""
                        [{"data":"10/03/2026","valor":"0.055131"},{"data":"09/03/2026","valor":"0.055130"}]
                        """, MediaType.APPLICATION_JSON));

        var points = client.fetch(BcbSgsClient.CDI_DAILY, LocalDate.of(2026, 2, 25), LocalDate.of(2026, 3, 10));

        // Ordenado cronologicamente mesmo se a fonte devolver fora de ordem.
        assertThat(points).extracting(BcbSgsClient.Point::date)
                .containsExactly(LocalDate.of(2026, 3, 9), LocalDate.of(2026, 3, 10));
        assertThat(points.getLast().value()).isEqualByComparingTo("0.055131");
        server.verify();
    }

    @Test
    void serverErrorEmptyAndMalformedBecomeUnavailable() {
        server.expect(requestTo(Matchers.containsString("sgs.432"))).andRespond(withServerError());
        assertThatThrownBy(() -> client.fetch(432, LocalDate.of(2026, 3, 1), LocalDate.of(2026, 3, 10)))
                .isInstanceOf(MarketDataUnavailableException.class);

        server.reset();
        server.expect(requestTo(Matchers.containsString("sgs.432")))
                .andRespond(withSuccess("[]", MediaType.APPLICATION_JSON));
        assertThatThrownBy(() -> client.fetch(432, LocalDate.of(2026, 3, 1), LocalDate.of(2026, 3, 10)))
                .isInstanceOf(MarketDataUnavailableException.class).hasMessageContaining("sem dados");

        server.reset();
        server.expect(requestTo(Matchers.containsString("sgs.432")))
                .andRespond(withSuccess("[{\"data\":\"2026-03-10\",\"valor\":\"15\"}]", MediaType.APPLICATION_JSON));
        assertThatThrownBy(() -> client.fetch(432, LocalDate.of(2026, 3, 1), LocalDate.of(2026, 3, 10)))
                .isInstanceOf(MarketDataUnavailableException.class).hasMessageContaining("formato");
    }
}
