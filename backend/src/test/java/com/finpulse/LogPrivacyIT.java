package com.finpulse;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.classic.spi.ThrowableProxyUtil;
import ch.qos.logback.core.read.ListAppender;
import com.finpulse.user.User;
import com.finpulse.user.UserRepository;
import com.jayway.jsonpath.JsonPath;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;

/**
 * Logs sem dados pessoais (PRD §7). Percorre os fluxos reais (cadastro, login, contas, importação, lançamento,
 * correção de categoria, contas fixas, plano, aporte, exclusão) e os de erro (senha errada, e-mail duplicado,
 * validação, JSON malformado, extrato inválido, token forjado, violação de constraint no banco) com valores
 * "sentinela", capturando <b>tudo</b> o que chega ao logger raiz com os níveis reais da aplicação. Nenhuma
 * sentinela pode aparecer: e-mail, senha, JWT, nomes de contas/cartões, descrições, valores e saldos.
 */
class LogPrivacyIT extends AbstractIntegrationTest {

    private static final String TAG = UUID.randomUUID().toString().substring(0, 8).toUpperCase();
    private static final String EMAIL = "fulano.sentinela." + TAG.toLowerCase() + "@privado.dev";
    private static final String SECRET_PASSWORD = "SenhaSentinela#" + TAG;
    private static final String BANK_NAME = "BancoSentinela" + TAG;
    private static final String CARD_NAME = "CartaoSentinela" + TAG;
    private static final String RESERVE_NAME = "ReservaSentinela" + TAG;
    private static final String CSV_DESCRIPTION = "PADARIASENTINELA" + TAG;
    // Palavras sem dígito: viram a chave da regra aprendida ("FARMACIA SENTINELA").
    private static final String MANUAL_DESCRIPTION = "Farmacia Sentinela " + TAG;
    private static final String BILL_NAME = "AluguelSentinela" + TAG;
    private static final String BALANCE = "98765.43";
    private static final String SALARY = "7654.21";
    private static final String CSV_AMOUNT = "-4321,87";
    private static final String MANUAL_AMOUNT = "321.09";
    private static final String BILL_AMOUNT = "1357.91";

    @Autowired
    UserRepository users;

    private final Logger root = (Logger) LoggerFactory.getLogger(org.slf4j.Logger.ROOT_LOGGER_NAME);
    private final ListAppender<ILoggingEvent> appender = new ListAppender<>();

    @BeforeEach
    void capture() {
        appender.start();
        root.addAppender(appender);
    }

    @AfterEach
    void release() {
        root.detachAppender(appender);
    }

    private String capturedLogs() {
        return appender.list.stream()
                .map(e -> e.getLoggerName() + " " + e.getFormattedMessage()
                        + (e.getThrowableProxy() == null ? "" : "\n" + ThrowableProxyUtil.asString(e.getThrowableProxy())))
                .collect(Collectors.joining("\n"));
    }

    @Test
    void noPersonalDataReachesTheLogsInHappyAndErrorFlows() throws Exception {
        stubMarket();
        List<String> sentinels = new ArrayList<>(List.of(EMAIL, TAG.toLowerCase(), TAG, SECRET_PASSWORD, BANK_NAME,
                CARD_NAME, RESERVE_NAME, CSV_DESCRIPTION, MANUAL_DESCRIPTION, "FARMACIA SENTINELA", "Farmacia Sentinela", BILL_NAME,
                BALANCE, "98765,43", "98.765,43", SALARY, "7.654,21", "7654,21", "4321.87", "4321,87", "4.321,87",
                MANUAL_AMOUNT, "321,09", BILL_AMOUNT, "1.357,91", "1357,91"));

        // ---------- caminho feliz ----------
        String register = mvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(json("{'email':'%s','password':'%s'}", EMAIL, SECRET_PASSWORD)))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        String token = JsonPath.read(register, "$.accessToken");
        String login = mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(json("{'email':'%s','password':'%s'}", EMAIL.toUpperCase(), SECRET_PASSWORD)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        String loginToken = JsonPath.read(login, "$.accessToken");
        sentinels.addAll(List.of(token, token.substring(token.lastIndexOf('.') + 1), loginToken,
                loginToken.substring(loginToken.lastIndexOf('.') + 1)));
        String bearer = "Bearer " + token;

        mvc.perform(put("/api/v1/profile").header(HttpHeaders.AUTHORIZATION, bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json("{'netSalary':'%s','payday':5,'estimateGroceriesMonthly':'900.00'}", SALARY)))
                .andExpect(status().isOk());
        String checking = createAccount(bearer,
                json("{'name':'%s','type':'CHECKING','balance':'%s'}", BANK_NAME, BALANCE));
        createAccount(bearer, json("{'name':'%s','type':'CREDIT_CARD','closingDay':3,'dueDay':10}", CARD_NAME));
        createAccount(bearer, json("{'name':'%s','type':'RESERVE','balance':'10.00'}", RESERVE_NAME));

        String csv = "Data;Descrição;Valor\n02/03/2026;" + CSV_DESCRIPTION + ";" + CSV_AMOUNT + "\n";
        mvc.perform(multipart("/api/v1/imports")
                        .file(new MockMultipartFile("file", "extrato.csv", MediaType.TEXT_PLAIN_VALUE,
                                csv.getBytes(StandardCharsets.UTF_8)))
                        .param("accountId", checking).header(HttpHeaders.AUTHORIZATION, bearer))
                .andExpect(status().isCreated());
        String created = mvc.perform(post("/api/v1/transactions").header(HttpHeaders.AUTHORIZATION, bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json("{'accountId':'%s','occurredOn':'2026-03-04','amount':'%s',"
                                + "'direction':'EXPENSE','description':'%s'}", checking, MANUAL_AMOUNT,
                                MANUAL_DESCRIPTION)))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        String txId = JsonPath.read(created, "$.id");
        mvc.perform(patch("/api/v1/transactions/" + txId + "/category").header(HttpHeaders.AUTHORIZATION, bearer)
                        .contentType(MediaType.APPLICATION_JSON).content(json("{'category':'HEALTH','learnRule':true}")))
                .andExpect(status().isOk());
        mvc.perform(post("/api/v1/bills").header(HttpHeaders.AUTHORIZATION, bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json("{'name':'%s','amount':'%s','dueDay':20,'paymentMethod':'ACCOUNT'}", BILL_NAME,
                                BILL_AMOUNT)))
                .andExpect(status().isCreated());
        mvc.perform(get("/api/v1/transactions").header(HttpHeaders.AUTHORIZATION, bearer))
                .andExpect(status().isOk());
        mvc.perform(get("/api/v1/cashflow/safe-balance").header(HttpHeaders.AUTHORIZATION, bearer))
                .andExpect(status().isOk());
        mvc.perform(get("/api/v1/plan/today").header(HttpHeaders.AUTHORIZATION, bearer))
                .andExpect(status().isOk());
        mvc.perform(post("/api/v1/contributions").header(HttpHeaders.AUTHORIZATION, bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json("{'items':[{'ticker':'ITUB4','quantity':'2','unitPrice':'35.00'}]}")))
                .andExpect(status().isCreated());

        // ---------- fluxos de erro ----------
        mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(json("{'email':'%s','password':'errada-%s'}", EMAIL, SECRET_PASSWORD)))
                .andExpect(status().isUnauthorized());
        mvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(json("{'email':'%s','password':'%s'}", EMAIL, SECRET_PASSWORD)))
                .andExpect(status().isConflict());
        mvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(json("{'email':'sem-arroba-%s','password':'curta'}", TAG)))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/v1/transactions").header(HttpHeaders.AUTHORIZATION, bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json("{'accountId':'%s','occurredOn':'2026-03-04','amount':'%s-abc',"
                                + "'direction':'EXPENSE','description':'%s'}", checking, BALANCE, MANUAL_DESCRIPTION)))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/v1/transactions").header(HttpHeaders.AUTHORIZATION, bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"description\": \"" + MANUAL_DESCRIPTION + "\", \"amount\": " + BALANCE))
                .andExpect(status().isBadRequest());
        String badCsv = "Data;Descrição;Valor\n99/99/2026;" + CSV_DESCRIPTION + ";" + CSV_AMOUNT + "\n";
        mvc.perform(multipart("/api/v1/imports")
                        .file(new MockMultipartFile("file", "extrato.csv", MediaType.TEXT_PLAIN_VALUE,
                                badCsv.getBytes(StandardCharsets.UTF_8)))
                        .param("accountId", checking).header(HttpHeaders.AUTHORIZATION, bearer))
                .andExpect(status().isUnprocessableContent());
        mvc.perform(get("/api/v1/profile").header(HttpHeaders.AUTHORIZATION, "Bearer " + token + "x" + TAG))
                .andExpect(status().isUnauthorized());

        // Violação de constraint no banco: o PostgreSQL devolve "Key (email)=(...) already exists".
        assertThatThrownBy(() -> users.saveAndFlush(new User(EMAIL, "hash-qualquer")))
                .isInstanceOf(DataIntegrityViolationException.class);

        // ---------- exclusão (LGPD) e uso do token revogado ----------
        mvc.perform(delete("/api/v1/me").header(HttpHeaders.AUTHORIZATION, bearer))
                .andExpect(status().isNoContent());
        mvc.perform(get("/api/v1/accounts").header(HttpHeaders.AUTHORIZATION, bearer))
                .andExpect(status().isUnauthorized());

        String logs = capturedLogs();
        assertThat(appender.list).as("o teste precisa de fato capturar logs").isNotEmpty();
        assertThat(logs).contains("import batch=", "user deleted id=");
        for (String sentinel : sentinels) {
            assertThat(logs).as("dado pessoal no log: %s", sentinel).doesNotContain(sentinel);
        }
    }
}
