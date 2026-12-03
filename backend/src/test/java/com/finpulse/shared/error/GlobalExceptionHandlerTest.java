package com.finpulse.shared.error;

import static org.assertj.core.api.Assertions.assertThat;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.classic.spi.ThrowableProxyUtil;
import ch.qos.logback.core.read.ListAppender;
import java.sql.SQLException;
import java.util.stream.Collectors;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.ProblemDetail;

/** Erros inesperados e de integridade nunca levam o conteúdo da mensagem para o log nem para a resposta. */
class GlobalExceptionHandlerTest {

    private static final String PII = "Failing row contains (fulano.sentinela@privado.dev, 98765.43, PADARIA SENTINELA)";

    private final GlobalExceptionHandler handler = new GlobalExceptionHandler();
    private final Logger logger = (Logger) LoggerFactory.getLogger(GlobalExceptionHandler.class);
    private final ListAppender<ILoggingEvent> appender = new ListAppender<>();

    @BeforeEach
    void attach() {
        appender.start();
        logger.addAppender(appender);
    }

    @AfterEach
    void detach() {
        logger.detachAppender(appender);
    }

    private String logs() {
        return appender.list.stream()
                .map(e -> e.getFormattedMessage()
                        + (e.getThrowableProxy() == null ? "" : ThrowableProxyUtil.asString(e.getThrowableProxy())))
                .collect(Collectors.joining("\n"));
    }

    @Test
    void unexpectedErrorLogsOnlyTypesAndReturnsGenericBodyWithCorrelationId() {
        var ex = new IllegalStateException("falhou para " + PII, new SQLException(PII));

        ProblemDetail pd = handler.handleUnexpected(ex);

        assertThat(pd.getStatus()).isEqualTo(500);
        assertThat(pd.getDetail()).doesNotContain("sentinela", "98765");
        String errorId = (String) pd.getProperties().get("errorId");
        assertThat(errorId).isNotBlank();
        assertThat(logs())
                .contains(errorId, "java.lang.IllegalStateException", "java.sql.SQLException")
                .doesNotContain("sentinela", "SENTINELA", "98765", "Failing row");
    }

    @Test
    void authenticationAndAccessDeniedKeepTheirStatusesAndHideMessages() {
        ProblemDetail unauthenticated = handler.handleAuthentication(
                new org.springframework.security.authentication.AuthenticationCredentialsNotFoundException(PII));
        ProblemDetail forbidden = handler.handleAccessDenied(
                new org.springframework.security.access.AccessDeniedException(PII));

        assertThat(unauthenticated.getStatus()).isEqualTo(401);
        assertThat(forbidden.getStatus()).isEqualTo(403);
        assertThat(unauthenticated.getDetail() + forbidden.getDetail()).doesNotContain("sentinela", "98765");
        assertThat(logs()).doesNotContain("sentinela", "98765");
    }

    @Test
    void dataIntegrityViolationIsGenericConflictWithoutDatabaseDetail() {
        var ex = new DataIntegrityViolationException("could not execute statement; " + PII, new SQLException(PII));

        ProblemDetail pd = handler.handleDataIntegrity(ex);

        assertThat(pd.getStatus()).isEqualTo(409);
        assertThat(pd.getDetail()).doesNotContain("sentinela", "98765");
        assertThat(logs()).contains("DataIntegrityViolationException")
                .doesNotContain("sentinela", "SENTINELA", "98765", "Failing row");
    }
}
