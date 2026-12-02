package com.finpulse;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

import com.finpulse.market.BcbSgsClient;
import com.finpulse.market.BrapiClient;
import com.jayway.jsonpath.JsonPath;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/**
 * Base dos testes de integração: contexto completo + PostgreSQL real (Testcontainers) + MockMvc.
 * O contexto (e o container) é compartilhado entre as classes. Cada teste cria seus próprios usuários
 * com e-mail único, então os testes não dependem de ordem nem de limpeza.
 */
// Propriedades inline vencem variáveis de ambiente e o .env: nenhum IT chama o LLM de verdade.
@SpringBootTest(properties = {"finpulse.explain.llm.enabled=false", "finpulse.explain.llm.api-key="})
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
public abstract class AbstractIntegrationTest {

    protected static final String PASSWORD = "senha-forte-123";

    @Autowired
    protected MockMvc mvc;

    /** Nenhum teste de integração chama BCB/Brapi de verdade (mocks no contexto compartilhado). */
    @MockitoBean
    protected BcbSgsClient bcbSgsClient;

    @MockitoBean
    protected BrapiClient brapiClient;

    /** Mercado estável: Selic 15%, CDI 0,055131% a.d., IPCA de 12 meses e preços fixos para os ativos cotados. */
    protected void stubMarket() {
        LocalDate ref = LocalDate.of(2026, 3, 10);
        when(bcbSgsClient.fetch(eq(BcbSgsClient.SELIC_TARGET), any(), any()))
                .thenReturn(List.of(new BcbSgsClient.Point(ref, new BigDecimal("15.00"))));
        when(bcbSgsClient.fetch(eq(BcbSgsClient.CDI_DAILY), any(), any()))
                .thenReturn(List.of(new BcbSgsClient.Point(ref, new BigDecimal("0.055131"))));
        List<BcbSgsClient.Point> ipca = new ArrayList<>();
        for (int i = 0; i < 12; i++) {
            ipca.add(new BcbSgsClient.Point(LocalDate.of(2025, 3, 1).plusMonths(i), new BigDecimal("0.40")));
        }
        when(bcbSgsClient.fetch(eq(BcbSgsClient.IPCA_MONTHLY), any(), any())).thenReturn(ipca);
        Map<String, String> prices = Map.ofEntries(Map.entry("BOVA11", "130.00"), Map.entry("IVVB11", "380.00"),
                Map.entry("SMAL11", "100.00"), Map.entry("DIVO11", "90.00"), Map.entry("ITUB4", "35.00"),
                Map.entry("WEGE3", "52.00"), Map.entry("TAEE11", "34.00"), Map.entry("VALE3", "60.00"),
                Map.entry("PETR4", "38.00"), Map.entry("ABEV3", "12.00"), Map.entry("KNRI11", "160.00"),
                Map.entry("HGLG11", "165.00"), Map.entry("XPML11", "105.00"), Map.entry("KNCR11", "103.00"),
                Map.entry("HGRU11", "120.00"));
        when(brapiClient.fetch(anyCollection())).thenAnswer(inv -> {
            Map<String, BrapiClient.RawQuote> out = new HashMap<>();
            for (Object t : inv.<java.util.Collection<?>>getArgument(0)) {
                String ticker = t.toString();
                if (prices.containsKey(ticker)) {
                    out.put(ticker, new BrapiClient.RawQuote(ticker, new BigDecimal(prices.get(ticker)),
                            Instant.parse("2026-03-10T20:00:00Z")));
                }
            }
            return out;
        });
    }

    protected static String uniqueEmail() {
        return "user-" + UUID.randomUUID() + "@teste.dev";
    }

    /** Cadastra um usuário novo e devolve o header "Bearer ...". */
    protected String registerUser() throws Exception {
        return registerUser(uniqueEmail());
    }

    protected String registerUser(String email) throws Exception {
        MvcResult res = mvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json("{'email':'%s','password':'%s'}", email, PASSWORD)))
                .andExpect(status().isCreated())
                .andReturn();
        return "Bearer " + JsonPath.read(res.getResponse().getContentAsString(), "$.accessToken");
    }

    /** Cria uma conta e devolve o id. */
    protected String createAccount(String bearer, String bodyJson) throws Exception {
        MvcResult res = mvc.perform(post("/api/v1/accounts")
                        .header(HttpHeaders.AUTHORIZATION, bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(bodyJson))
                .andExpect(status().isCreated())
                .andReturn();
        return JsonPath.read(res.getResponse().getContentAsString(), "$.id");
    }

    protected String createChecking(String bearer) throws Exception {
        return createAccount(bearer, json("{'name':'Conta Corrente','type':'CHECKING','balance':'1500.00'}"));
    }

    /** Permite escrever JSON com aspas simples nos testes: {'a':'b'} → {"a":"b"}. */
    protected static String json(String template, Object... args) {
        return String.format(template, args).replace('\'', '"');
    }
}
