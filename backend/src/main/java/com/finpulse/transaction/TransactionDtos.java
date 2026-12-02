package com.finpulse.transaction;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PastOrPresent;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Page;

public final class TransactionDtos {

    private TransactionDtos() {
    }

    public enum Direction { EXPENSE, INCOME }

    public record TransactionResponse(
            UUID id, UUID accountId, LocalDate occurredOn, BigDecimal amount, String description,
            TransactionCategory category, CategorySource categorySource, TransactionSource source) {

        static TransactionResponse from(Transaction t) {
            return new TransactionResponse(t.getId(), t.getAccountId(), t.getOccurredOn(), t.getAmount(),
                    t.getDescription(), t.getCategory(), t.getCategorySource(), t.getSource());
        }
    }

    /**
     * Lançamento manual. O valor é sempre positivo e o sentido vem de {@code direction},
     * para evitar confusão de sinal no cliente.
     */
    public record CreateTransactionRequest(
            @NotNull(message = "informe a conta") UUID accountId,
            @NotNull(message = "informe a data") @PastOrPresent(message = "a data não pode estar no futuro")
            LocalDate occurredOn,
            @NotNull(message = "informe o valor") @DecimalMin(value = "0.01", message = "o valor deve ser positivo")
            @Digits(integer = 17, fraction = 2, message = "no máximo 2 casas decimais") BigDecimal amount,
            @NotNull(message = "informe se é gasto ou entrada") Direction direction,
            @NotBlank(message = "informe a descrição") @Size(max = 500) String description,
            TransactionCategory category) {
    }

    /**
     * Correção de categoria. Com {@code learnRule = true}, cria/atualiza uma regra do usuário com
     * {@code keyword} (ou a chave do estabelecimento extraída da descrição) e reaplica às transações existentes.
     */
    public record UpdateCategoryRequest(
            @NotNull(message = "informe a categoria") TransactionCategory category,
            boolean learnRule,
            @Size(min = 3, max = 100) String keyword) {
    }

    public record UpdateCategoryResponse(TransactionResponse transaction, String learnedKeyword, int reappliedCount) {
    }

    public record PageResponse<T>(List<T> content, int page, int size, long totalElements, int totalPages) {

        static <T> PageResponse<T> from(Page<T> p) {
            return new PageResponse<>(p.getContent(), p.getNumber(), p.getSize(), p.getTotalElements(),
                    p.getTotalPages());
        }
    }
}
