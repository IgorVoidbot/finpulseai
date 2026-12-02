package com.finpulse.bill;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.UUID;

public final class BillDtos {

    private BillDtos() {
    }

    public record BillResponse(UUID id, String name, BigDecimal amount, int dueDay, PaymentMethod paymentMethod,
            String matchKeyword, boolean active) {

        static BillResponse from(RecurringBill b) {
            return new BillResponse(b.getId(), b.getName(), b.getAmount(), b.getDueDay(), b.getPaymentMethod(),
                    b.getMatchKeyword(), b.isActive());
        }
    }

    /**
     * Criação/atualização (PUT completo). {@code matchKeyword} é o trecho da descrição do extrato que identifica o
     * pagamento (ex.: "ENEL"); se omitido, a reconciliação usa o nome da conta.
     */
    public record BillRequest(
            @NotBlank(message = "informe o nome") @Size(max = 80) String name,
            @NotNull(message = "informe o valor") @DecimalMin(value = "0.01", message = "o valor deve ser positivo")
            @Digits(integer = 17, fraction = 2, message = "no máximo 2 casas decimais") BigDecimal amount,
            @NotNull(message = "informe o dia de vencimento") @Min(1) @Max(31) Integer dueDay,
            @NotNull(message = "informe a forma de pagamento") PaymentMethod paymentMethod,
            @Size(min = 3, max = 100, message = "a palavra-chave deve ter entre 3 e 100 caracteres")
            String matchKeyword,
            Boolean active) {
    }
}
