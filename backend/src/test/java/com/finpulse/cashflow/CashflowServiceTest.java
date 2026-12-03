package com.finpulse.cashflow;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.finpulse.account.AccountRepository;
import com.finpulse.bill.RecurringBillRepository;
import com.finpulse.config.TimeConfig;
import com.finpulse.shared.event.FinancialDataChanged;
import com.finpulse.shared.event.UserDeleted;
import com.finpulse.shared.time.BankingCalendar;
import com.finpulse.transaction.TransactionRepository;
import com.finpulse.user.FinancialProfile;
import com.finpulse.user.FinancialProfileRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Comportamento do cache do Saldo Livre: virada do dia, invalidação e corrida leitura × escrita. */
class CashflowServiceTest {

    /** Relógio ajustável para simular a virada da meia-noite. */
    static final class MutableClock extends Clock {
        private Instant now;

        MutableClock(Instant now) {
            this.now = now;
        }

        void set(Instant instant) {
            this.now = instant;
        }

        @Override
        public ZoneId getZone() {
            return TimeConfig.BRAZIL;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now;
        }
    }

    private static final UUID USER = UUID.randomUUID();
    private final FinancialProfileRepository profiles = mock(FinancialProfileRepository.class);
    private final AccountRepository accounts = mock(AccountRepository.class);
    private final RecurringBillRepository bills = mock(RecurringBillRepository.class);
    private final TransactionRepository transactions = mock(TransactionRepository.class);
    // 10/03/2026 23:59 em Brasília.
    private final MutableClock clock = new MutableClock(Instant.parse("2026-03-11T02:59:00Z"));
    private CashflowService service;
    private FinancialProfile profile;

    @BeforeEach
    void setUp() {
        profile = new FinancialProfile(USER);
        profile.setPayday((short) 5);
        when(profiles.findById(USER)).thenReturn(Optional.of(profile));
        when(accounts.findAllByUserIdOrderByCreatedAtAsc(USER)).thenReturn(List.of());
        when(bills.findAllByUserIdAndActiveTrue(USER)).thenReturn(List.of());
        when(transactions.findAllByUserIdAndOccurredOnBetween(any(), any(), any())).thenReturn(List.of());
        when(transactions.findEarliestOccurredOn(USER)).thenReturn(Optional.empty());
        service = new CashflowService(profiles, accounts, bills, transactions, new BankingCalendar(), clock);
    }

    @Test
    void cachesWithinTheSameDay() {
        service.safeBalance(USER);
        service.safeBalance(USER);
        verify(profiles, times(1)).findById(USER);
    }

    @Test
    void midnightRolloverRecomputesWithoutAnyWrite() {
        var before = service.safeBalance(USER);
        assertThat(before.today()).isEqualTo(LocalDate.of(2026, 3, 10));
        assertThat(before.daysRemaining()).isEqualTo(23);

        clock.set(Instant.parse("2026-03-11T03:01:00Z")); // 11/03 00:01 em Brasília
        var after = service.safeBalance(USER);

        assertThat(after.today()).isEqualTo(LocalDate.of(2026, 3, 11));
        assertThat(after.daysRemaining()).isEqualTo(22);
        verify(profiles, times(2)).findById(USER);
    }

    @Test
    void invalidationEventForcesRecompute() {
        service.safeBalance(USER);
        service.onFinancialDataChanged(new FinancialDataChanged(USER));
        service.safeBalance(USER);
        verify(profiles, times(2)).findById(USER);
    }

    @Test
    void readThatStartedBeforeInvalidationDoesNotRepopulateStaleValue() {
        // Simula: o GET lê o banco; antes de gravar no cache, uma escrita comita e invalida.
        AtomicBoolean firstRead = new AtomicBoolean(true);
        when(profiles.findById(USER)).thenAnswer(inv -> {
            if (firstRead.getAndSet(false)) {
                service.onFinancialDataChanged(new FinancialDataChanged(USER));
            }
            return Optional.of(profile);
        });

        service.safeBalance(USER); // resultado possivelmente velho: devolvido, mas NÃO cacheado
        service.safeBalance(USER); // recalcula e cacheia
        service.safeBalance(USER); // servido do cache
        verify(profiles, times(2)).findById(USER);
    }

    @Test
    void userDeletionDropsCacheAndGenerationOfThatUserOnly() {
        UUID other = UUID.randomUUID();
        stubEmptyUser(other);
        service.safeBalance(USER);
        service.safeBalance(other);

        service.onUserDeleted(new UserDeleted(USER));

        assertThat(service.isCached(USER)).isFalse();
        assertThat(service.hasGeneration(USER)).isFalse();
        assertThat(service.isCached(other)).isTrue();
        assertThat(service.hasGeneration(other)).isTrue();
        service.safeBalance(other);
        verify(profiles, times(1)).findById(other); // o cache do outro usuário seguiu valendo
    }

    @Test
    void readInFlightDuringUserDeletionDoesNotRepopulateCache() {
        // O GET lê o banco; antes de gravar no cache, a exclusão do usuário comita.
        when(profiles.findById(USER)).thenAnswer(inv -> {
            service.onUserDeleted(new UserDeleted(USER));
            return Optional.of(profile);
        });

        service.safeBalance(USER);

        assertThat(service.isCached(USER)).isFalse();
        assertThat(service.hasGeneration(USER)).isFalse();
    }

    private void stubEmptyUser(UUID id) {
        FinancialProfile p = new FinancialProfile(id);
        p.setPayday((short) 5);
        when(profiles.findById(id)).thenReturn(Optional.of(p));
        when(accounts.findAllByUserIdOrderByCreatedAtAsc(id)).thenReturn(List.of());
        when(bills.findAllByUserIdAndActiveTrue(id)).thenReturn(List.of());
        when(transactions.findEarliestOccurredOn(id)).thenReturn(Optional.empty());
    }

    @Test
    void invalidationOfAnotherUserDoesNotAffectCache() {
        service.safeBalance(USER);
        service.onFinancialDataChanged(new FinancialDataChanged(UUID.randomUUID()));
        service.safeBalance(USER);
        verify(profiles, times(1)).findById(USER);
    }
}
