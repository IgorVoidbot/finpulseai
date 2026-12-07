package com.finpulse.transaction;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.finpulse.account.Account;
import com.finpulse.account.AccountType;
import com.finpulse.config.TimeConfig;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZonedDateTime;
import org.junit.jupiter.api.Test;

/** Bordas: gasto entre referência e registro, gasto já incluído e gasto posterior no mesmo dia civil. */
class ManualTemporalIntegrityTest {

    private static boolean wouldAdjust(Instant confirmedAt, LocalDate occurredOn) {
        Account checking = mock(Account.class);
        when(checking.getType()).thenReturn(AccountType.CHECKING);
        when(checking.getBalanceUpdatedAt()).thenReturn(confirmedAt);
        return TransactionService.adjustsBalance(checking, occurredOn);
    }

    @Test
    void m02UsingReferenceOrImportTimeChangesClassificationOfInterveningExpense() {
        var reference = Instant.parse("2026-03-02T21:00:00Z");
        var expenseDate = LocalDate.of(2026, 3, 3);
        var importedAt = Instant.parse("2026-03-04T21:00:00Z");
        assertThat(wouldAdjust(reference, expenseDate)).isTrue();
        assertThat(wouldAdjust(importedAt, expenseDate)).isFalse();
    }

    @Test
    void m05AndM06SameDayRuleCannotDistinguishExpensesBeforeAndAfterConfirmation() {
        var confirmation = ZonedDateTime.of(2026, 3, 2, 18, 0, 0, 0, TimeConfig.BRAZIL);
        var includedAt = confirmation.minusHours(2);
        var subsequentAt = confirmation.plusHours(2);
        assertThat(wouldAdjust(confirmation.toInstant(), includedAt.toLocalDate()))
                .as("M-05: gasto das 16h já incluído na confirmação das 18h").isTrue();
        assertThat(wouldAdjust(confirmation.toInstant(), subsequentAt.toLocalDate()))
                .as("M-06: gasto das 20h posterior à confirmação das 18h").isTrue();
    }
}
