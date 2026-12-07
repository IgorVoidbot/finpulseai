package com.finpulse.account;

import static org.assertj.core.api.Assertions.assertThat;

import com.finpulse.account.AccountDtos.UpdateAccountRequest;
import com.finpulse.portfolio.ContributionController;
import com.finpulse.portfolio.ContributionDtos.ContributionRequest;
import com.finpulse.transaction.TransactionController;
import com.finpulse.transaction.TransactionDtos.CreateTransactionRequest;
import jakarta.persistence.Version;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Null;
import java.lang.reflect.Method;
import java.lang.reflect.RecordComponent;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Arrays;
import java.util.Objects;
import java.util.UUID;
import java.util.stream.Stream;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.web.bind.annotation.RequestHeader;

/**
 * Bordas: renomeação e versão de uma conta, chave de operação declarada para lançamento e aporte.
 * Inspeção dos tipos em memória. Filtros HTTP, constraints efetivas e concorrência ficam fora da medida.
 */
class MetadataTemporalIntegrityTest {

    // Substitui, na S7-12, a caracterização da S7-01 "o PUT exige saldo e a conta não tem versão" (registrada na
    // MATRIX.md, M-07): o contrato mudou de propósito com a decisão D-08.
    @Test
    void m07UpdateRejectsBalanceAndAccountHasMappedVersionField() throws ReflectiveOperationException {
        assertThat(UpdateAccountRequest.class.getDeclaredField("balance").isAnnotationPresent(Null.class)).isTrue();
        assertThat(Account.class.getDeclaredFields()).anyMatch(field -> field.isAnnotationPresent(Version.class));
    }

    @Test
    void m07EntityRenamePreservesBalanceAndOriginalConfirmation() {
        var account = new Account(new UUID(0, 1), "Conta", AccountType.CHECKING,
                new BigDecimal("12.34"), null, null);
        // Account usa o relógio de sistema na construção. Só comparamos com a referência capturada.
        Instant originalConfirmation = account.getBalanceUpdatedAt();
        account.rename("Principal");
        assertThat(account.getName()).isEqualTo("Principal");
        assertThat(account.getBalance()).isEqualByComparingTo("12.34");
        assertThat(account.getBalanceUpdatedAt()).isEqualTo(originalConfirmation);
    }

    @Test
    void m07MetadataEditDoesNotRequireBalance() {
        assertThat(Arrays.stream(UpdateAccountRequest.class.getRecordComponents())
                .filter(component -> component.getName().equals("balance"))
                .map(RecordComponent::getAccessor))
                .noneMatch(accessor -> accessor.isAnnotationPresent(NotNull.class));
    }

    private static Stream<Arguments> operations() {
        return Stream.of(Arguments.of(TransactionController.class, CreateTransactionRequest.class),
                Arguments.of(ContributionController.class, ContributionRequest.class));
    }

    @ParameterizedTest
    @MethodSource("operations")
    void m09CurrentDeclarationLacksExplicitClientKey(Class<?> controller, Class<?> body) {
        assertThat(declaresClientKey(controller, body)).isFalse();
    }

    @Disabled("R-35: contrato planejado de chave explícita do cliente na S7-13")
    @ParameterizedTest
    @MethodSource("operations")
    void m09PlannedDeclarationAcceptsExplicitClientKey(Class<?> controller, Class<?> body) {
        assertThat(declaresClientKey(controller, body)).isTrue();
    }

    // Mede as convenções de nome abaixo. Um filtro global ou outro transporte exige outra evidência.
    private static boolean declaresClientKey(Class<?> controller, Class<?> body) {
        Method handler = Arrays.stream(controller.getDeclaredMethods())
                .filter(method -> Arrays.asList(method.getParameterTypes()).contains(body))
                .findFirst().orElseThrow();
        boolean keyHeader = Arrays.stream(handler.getParameters())
                .map(parameter -> parameter.getAnnotation(RequestHeader.class))
                .filter(Objects::nonNull)
                .anyMatch(header -> "Idempotency-Key".equalsIgnoreCase(header.name())
                        || "Idempotency-Key".equalsIgnoreCase(header.value()));
        return keyHeader || Arrays.stream(body.getRecordComponents())
                .anyMatch(component -> component.getName().equals("idempotencyKey"));
    }
}
