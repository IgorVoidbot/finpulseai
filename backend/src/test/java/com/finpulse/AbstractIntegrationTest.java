package com.finpulse;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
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

/**
 * Base dos testes de integração: contexto completo + PostgreSQL real (Testcontainers) + MockMvc.
 * O contexto (e o container) é compartilhado entre as classes. Cada teste cria seus próprios usuários
 * com e-mail único, então os testes não dependem de ordem nem de limpeza.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
public abstract class AbstractIntegrationTest {

    protected static final String PASSWORD = "senha-forte-123";

    @Autowired
    protected MockMvc mvc;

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
