package com.finpulse.shared.error;

import com.finpulse.ingestion.StatementParseException;
import com.finpulse.market.MarketDataUnavailableException;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

/**
 * Converte exceções em respostas RFC 9457 ({@code application/problem+json}) com mensagens em português.
 *
 * <p><b>Logs sem dados pessoais (PRD §7):</b> mensagens de exceção podem carregar valores, e-mails e descrições
 * (ex.: o {@code Detail: Failing row contains (...)} do PostgreSQL dentro de uma
 * {@link DataIntegrityViolationException}). Por isso nenhum handler daqui loga {@code getMessage()} nem a
 * stack trace com mensagens: o erro inesperado registra só os tipos, o ponto do código e um {@code errorId}
 * que também vai na resposta, para correlacionar.
 */
@RestControllerAdvice
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(NotFoundException.class)
    ProblemDetail handleNotFound(NotFoundException ex) {
        return problem(HttpStatus.NOT_FOUND, "Recurso não encontrado", ex.getMessage());
    }

    @ExceptionHandler(ConflictException.class)
    ProblemDetail handleConflict(ConflictException ex) {
        return problem(HttpStatus.CONFLICT, "Conflito", ex.getMessage());
    }

    @ExceptionHandler(BusinessRuleException.class)
    ProblemDetail handleBusinessRule(BusinessRuleException ex) {
        return problem(HttpStatus.UNPROCESSABLE_CONTENT, "Regra de negócio violada", ex.getMessage());
    }

    @ExceptionHandler(StatementParseException.class)
    ProblemDetail handleParse(StatementParseException ex) {
        ProblemDetail pd = problem(HttpStatus.UNPROCESSABLE_CONTENT, "Arquivo inválido", ex.getMessage());
        if (ex.lineNumber() > 0) {
            pd.setProperty("line", ex.lineNumber());
        }
        return pd;
    }

    @ExceptionHandler(MarketDataUnavailableException.class)
    ProblemDetail handleMarketUnavailable(MarketDataUnavailableException ex) {
        return problem(HttpStatus.SERVICE_UNAVAILABLE, "Dados de mercado indisponíveis",
                "Não foi possível obter dados de mercado agora. Tente novamente em alguns minutos.");
    }

    @ExceptionHandler(BadCredentialsException.class)
    ProblemDetail handleBadCredentials(BadCredentialsException ex) {
        return problem(HttpStatus.UNAUTHORIZED, "Não autorizado", "E-mail ou senha inválidos.");
    }

    /** Violação de constraint que escapou da validação: resposta genérica, sem o detalhe do banco. */
    @ExceptionHandler(DataIntegrityViolationException.class)
    ProblemDetail handleDataIntegrity(DataIntegrityViolationException ex) {
        log.warn("data integrity violation type={} root={}", ex.getClass().getSimpleName(),
                rootCause(ex).getClass().getName());
        return problem(HttpStatus.CONFLICT, "Conflito",
                "Os dados enviados conflitam com o estado atual. Revise e tente novamente.");
    }

    @ExceptionHandler(AuthenticationException.class)
    ProblemDetail handleAuthentication(AuthenticationException ex) {
        return problem(HttpStatus.UNAUTHORIZED, "Não autorizado", "Autenticação necessária.");
    }

    @ExceptionHandler(AccessDeniedException.class)
    ProblemDetail handleAccessDenied(AccessDeniedException ex) {
        return problem(HttpStatus.FORBIDDEN, "Acesso negado", "Você não tem permissão para esta operação.");
    }

    /**
     * Último recurso. Sem este handler a exceção sobe ao container, que loga a mensagem e a stack trace inteiras.
     * As exceções do Spring MVC (400, 404, 405...) continuam nos handlers mais específicos da classe-mãe.
     */
    @ExceptionHandler(Exception.class)
    ProblemDetail handleUnexpected(Exception ex) {
        String errorId = UUID.randomUUID().toString();
        Throwable root = rootCause(ex);
        log.error("unexpected error errorId={} type={} root={} at={}", errorId, ex.getClass().getName(),
                root.getClass().getName(), firstFrame(root));
        ProblemDetail pd = problem(HttpStatus.INTERNAL_SERVER_ERROR, "Erro interno",
                "Ocorreu um erro inesperado. Tente novamente em instantes.");
        pd.setProperty("errorId", errorId);
        return pd;
    }

    @Override
    protected @Nullable ResponseEntity<Object> handleMethodArgumentNotValid(
            MethodArgumentNotValidException ex, HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        Map<String, String> errors = new LinkedHashMap<>();
        for (FieldError fe : ex.getBindingResult().getFieldErrors()) {
            errors.putIfAbsent(fe.getField(), fe.getDefaultMessage());
        }
        ProblemDetail pd = problem(HttpStatus.BAD_REQUEST, "Dados inválidos", "Verifique os campos informados.");
        pd.setProperty("errors", errors);
        return ResponseEntity.badRequest().body(pd);
    }

    @Override
    protected @Nullable ResponseEntity<Object> handleMaxUploadSizeExceededException(
            MaxUploadSizeExceededException ex, HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        ProblemDetail pd = problem(HttpStatus.CONTENT_TOO_LARGE, "Arquivo muito grande",
                "O arquivo excede o tamanho máximo permitido.");
        return ResponseEntity.status(HttpStatus.CONTENT_TOO_LARGE).body(pd);
    }

    static Throwable rootCause(Throwable ex) {
        Throwable t = ex;
        for (int depth = 0; t.getCause() != null && t.getCause() != t && depth < 20; depth++) {
            t = t.getCause();
        }
        return t;
    }

    /** Onde a exceção nasceu (classe.método:linha), de preferência no código do FinPulse. Sem mensagem. */
    static String firstFrame(Throwable t) {
        StackTraceElement[] frames = t.getStackTrace();
        for (StackTraceElement f : frames) {
            if (f.getClassName().startsWith("com.finpulse.")) {
                return f.getClassName() + "." + f.getMethodName() + ":" + f.getLineNumber();
            }
        }
        return frames.length == 0 ? "?" : frames[0].getClassName() + "." + frames[0].getMethodName() + ":"
                + frames[0].getLineNumber();
    }

    private static ProblemDetail problem(HttpStatus status, String title, String detail) {
        ProblemDetail pd = ProblemDetail.forStatusAndDetail(status, detail);
        pd.setTitle(title);
        return pd;
    }
}
