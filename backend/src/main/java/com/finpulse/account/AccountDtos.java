package com.finpulse.account;

import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Null;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public final class AccountDtos {

    private AccountDtos() {
    }

    public record AccountResponse(
            UUID id, String name, AccountType type, BigDecimal balance, Instant balanceUpdatedAt,
            Integer closingDay, Integer dueDay, long version) {

        static AccountResponse from(Account a) {
            return new AccountResponse(a.getId(), a.getName(), a.getType(), a.getBalance(), a.getBalanceUpdatedAt(),
                    a.getClosingDay() == null ? null : a.getClosingDay().intValue(),
                    a.getDueDay() == null ? null : a.getDueDay().intValue(), a.getVersion());
        }
    }

    /** Cartão de crédito exige {@code closingDay} e {@code dueDay}; os demais tipos não aceitam esses campos. */
    public record CreateAccountRequest(
            @NotBlank(message = "informe o nome da conta") @Size(max = 80) String name,
            @NotNull(message = "informe o tipo da conta") AccountType type,
            @Digits(integer = 17, fraction = 2) BigDecimal balance,
            @Min(1) @Max(31) Integer closingDay,
            @Min(1) @Max(31) Integer dueDay) {
    }

    /**
     * Edição de metadados (nome e ciclo do cartão). Não altera saldo (S7-12, D-08). Um {@code balance} enviado
     * (cliente antigo) é recusado com 400 em vez de ignorado: ignorar mostraria "salvo" sem gravar o saldo que a
     * pessoa declarou. Saldo muda só por {@link ConfirmBalanceRequest}.
     */
    public record UpdateAccountRequest(
            @NotBlank(message = "informe o nome da conta") @Size(max = 80) String name,
            @Null(message = "o saldo não é alterado aqui; atualize a página e use a confirmação de saldo")
            BigDecimal balance,
            @Min(1) @Max(31) Integer closingDay,
            @Min(1) @Max(31) Integer dueDay) {
    }

    /**
     * Confirmação absoluta do saldo: "o saldo real agora é X". {@code expectedVersion} é a versão da conta que o
     * cliente leu; se a conta mudou desde então, a confirmação é recusada com 409.
     */
    public record ConfirmBalanceRequest(
            @NotNull(message = "informe o saldo") @Digits(integer = 17, fraction = 2,
                    message = "no máximo 2 casas decimais") BigDecimal balance,
            @NotNull(message = "informe a versão da conta") Long expectedVersion) {
    }
}
