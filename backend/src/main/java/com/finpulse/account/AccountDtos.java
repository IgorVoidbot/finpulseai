package com.finpulse.account;

import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public final class AccountDtos {

    private AccountDtos() {
    }

    public record AccountResponse(
            UUID id, String name, AccountType type, BigDecimal balance, Instant balanceUpdatedAt,
            Integer closingDay, Integer dueDay) {

        static AccountResponse from(Account a) {
            return new AccountResponse(a.getId(), a.getName(), a.getType(), a.getBalance(), a.getBalanceUpdatedAt(),
                    a.getClosingDay() == null ? null : a.getClosingDay().intValue(),
                    a.getDueDay() == null ? null : a.getDueDay().intValue());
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

    public record UpdateAccountRequest(
            @NotBlank(message = "informe o nome da conta") @Size(max = 80) String name,
            @NotNull(message = "informe o saldo") @Digits(integer = 17, fraction = 2) BigDecimal balance,
            @Min(1) @Max(31) Integer closingDay,
            @Min(1) @Max(31) Integer dueDay) {
    }
}
