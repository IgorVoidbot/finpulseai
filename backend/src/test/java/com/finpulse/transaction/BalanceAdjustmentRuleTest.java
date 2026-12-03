package com.finpulse.transaction;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.finpulse.account.Account;
import com.finpulse.account.AccountType;
import java.time.Instant;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;

/** Regra de quando um lançamento manual ajusta o saldo (S6-03). */
class BalanceAdjustmentRuleTest {

    private static Account account(AccountType type, String confirmedAtUtc) {
        Account a = mock(Account.class);
        when(a.getType()).thenReturn(type);
        when(a.getBalanceUpdatedAt()).thenReturn(Instant.parse(confirmedAtUtc));
        return a;
    }

    @Test
    void confirmationDayIsTheBrazilianCivilDay() {
        // 02:30 UTC de 10/03 = 23:30 de 09/03 em Brasília: o saldo foi confirmado no dia 09.
        Account checking = account(AccountType.CHECKING, "2026-03-10T02:30:00Z");
        assertThat(TransactionService.adjustsBalance(checking, LocalDate.parse("2026-03-09"))).isTrue();
        assertThat(TransactionService.adjustsBalance(checking, LocalDate.parse("2026-03-10"))).isTrue();
        assertThat(TransactionService.adjustsBalance(checking, LocalDate.parse("2026-03-08"))).isFalse();
    }

    @Test
    void onlyCashAccountsAreAdjusted() {
        String at = "2026-03-10T12:00:00Z";
        LocalDate day = LocalDate.parse("2026-03-10");
        assertThat(TransactionService.adjustsBalance(account(AccountType.CHECKING, at), day)).isTrue();
        assertThat(TransactionService.adjustsBalance(account(AccountType.RESERVE, at), day)).isTrue();
        assertThat(TransactionService.adjustsBalance(account(AccountType.CREDIT_CARD, at), day)).isFalse();
        assertThat(TransactionService.adjustsBalance(account(AccountType.INVESTMENT, at), day)).isFalse();
    }
}
