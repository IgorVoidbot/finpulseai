package com.finpulse.portfolio;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.PastOrPresent;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public final class ContributionDtos {

    private ContributionDtos() {
    }

    /**
     * Item confirmado. Renda variável: {@code quantity} (inteira) e {@code unitPrice} obrigatórios, e o valor é
     * calculado como quantidade × preço. Renda fixa/reserva: {@code amount} obrigatório.
     */
    public record ItemRequest(
            @NotBlank(message = "informe o ativo") String ticker,
            @DecimalMin(value = "0.01", message = "o valor deve ser positivo")
            @Digits(integer = 17, fraction = 2, message = "no máximo 2 casas decimais") BigDecimal amount,
            @DecimalMin(value = "1", message = "a quantidade deve ser ao menos 1")
            @Digits(integer = 12, fraction = 0, message = "a quantidade deve ser inteira") BigDecimal quantity,
            @DecimalMin(value = "0.01", message = "o preço deve ser positivo")
            @Digits(integer = 17, fraction = 2, message = "no máximo 2 casas decimais") BigDecimal unitPrice) {
    }

    /**
     * "Já investi esse valor". {@code fromAccountId}: conta corrente de onde saiu o dinheiro (padrão: a primeira
     * conta corrente). O saldo dela é reduzido pelo total, para o Saldo Livre não contar esse dinheiro de novo.
     */
    public record ContributionRequest(
            @PastOrPresent(message = "a data não pode estar no futuro") LocalDate contributionDate,
            UUID fromAccountId,
            @NotEmpty(message = "informe ao menos um item") @Size(max = 10) List<@Valid ItemRequest> items) {
    }

    public record ItemResponse(String ticker, AssetClass assetClass, BigDecimal amount, BigDecimal quantity,
            BigDecimal unitPrice) {
    }

    public record ContributionResponse(UUID id, LocalDate contributionDate, BigDecimal totalAmount,
            List<ItemResponse> items, UUID fromAccountId, BigDecimal fromAccountBalance, BigDecimal reserveBalance) {
    }
}
