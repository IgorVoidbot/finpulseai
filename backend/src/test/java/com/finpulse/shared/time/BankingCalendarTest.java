package com.finpulse.shared.time;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDate;
import java.time.YearMonth;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/*
 * Bordas: Páscoa em anos conhecidos; Carnaval, Sexta-feira Santa, Corpus Christi; 20/11 só a partir de 2024;
 * salário em sábado, domingo, feriado e feriado emendado com fim de semana; dia 31 em mês de 30 dias;
 * 29/30/31 em fevereiro bissexto e não bissexto; virada de ano; hoje = dia do salário; véspera do salário;
 * antecipação que cai no mês anterior.
 */
class BankingCalendarTest {

    private final BankingCalendar cal = new BankingCalendar();

    @ParameterizedTest(name = "Páscoa {0} = {1}")
    @CsvSource({"2024, 2024-03-31", "2025, 2025-04-20", "2026, 2026-04-05", "2027, 2027-03-28", "2038, 2038-04-25"})
    void computesEaster(int year, LocalDate expected) {
        assertThat(BankingCalendar.easterSunday(year)).isEqualTo(expected);
    }

    @Test
    void movableHolidaysOf2026() {
        // Páscoa 05/04/2026 → Carnaval 16 e 17/02, Sexta Santa 03/04, Corpus Christi 04/06.
        assertThat(cal.isHoliday(LocalDate.of(2026, 2, 16))).isTrue();
        assertThat(cal.isHoliday(LocalDate.of(2026, 2, 17))).isTrue();
        assertThat(cal.isHoliday(LocalDate.of(2026, 2, 18))).isFalse(); // quarta de cinzas tem expediente
        assertThat(cal.isHoliday(LocalDate.of(2026, 4, 3))).isTrue();
        assertThat(cal.isHoliday(LocalDate.of(2026, 6, 4))).isTrue();
        assertThat(cal.holidays(2026)).hasSize(13);
    }

    @Test
    void consciousnessDayOnlyFrom2024() {
        assertThat(cal.isHoliday(LocalDate.of(2023, 11, 20))).isFalse();
        assertThat(cal.isHoliday(LocalDate.of(2024, 11, 20))).isTrue();
    }

    @ParameterizedTest(name = "{0}: payday {1} → {2}")
    @CsvSource({
            "2026-03, 5, 2026-03-05",   // quinta-feira, dia útil
            "2026-04, 5, 2026-04-02",   // domingo 05/04 → sábado 04 → Sexta Santa 03 → quinta 02/04
            "2026-09, 7, 2026-09-04",   // 07/09 segunda (feriado) → sexta 04/09
            "2026-06, 30, 2026-06-30",  // terça
            "2026-04, 31, 2026-04-30",  // abril tem 30 dias → quinta 30/04
            "2026-02, 30, 2026-02-27",  // fevereiro não bissexto → 28 (sábado) → sexta 27
            "2028-02, 31, 2028-02-25",  // bissexto → 29/02 é terça de Carnaval (Páscoa 16/04/2028) → sexta 25/02
            "2032-02, 31, 2032-02-27",  // bissexto sem Carnaval no fim do mês → 29/02 domingo → sexta 27
            "2026-11, 20, 2026-11-19",  // 20/11 sexta (feriado) → quinta 19/11
            "2026-02, 16, 2026-02-13",  // segunda de Carnaval → sexta 13/02
            "2026-02, 17, 2026-02-13",  // terça de Carnaval → (seg também feriado) → sexta 13/02
            "2027-01, 1, 2026-12-31"    // 01/01/2027 sexta (feriado) → quinta 31/12/2026: antecipa para o ano anterior
    })
    void effectivePaydayAnticipates(String month, int payday, LocalDate expected) {
        assertThat(cal.effectivePayday(YearMonth.parse(month), payday)).isEqualTo(expected);
    }

    @Test
    void nextPaydayIsStrictlyAfterToday() {
        // Hoje é o dia efetivo do salário: o próximo é o do mês seguinte.
        assertThat(cal.nextPayday(LocalDate.of(2026, 3, 5), 5)).isEqualTo(LocalDate.of(2026, 4, 2));
        // Véspera do salário.
        assertThat(cal.nextPayday(LocalDate.of(2026, 3, 4), 5)).isEqualTo(LocalDate.of(2026, 3, 5));
        // Salário de abril antecipado para 02/04: em 03/04 o próximo já é o de maio (05/05, terça).
        assertThat(cal.nextPayday(LocalDate.of(2026, 4, 3), 5)).isEqualTo(LocalDate.of(2026, 5, 5));
    }

    @Test
    void nextPaydayCrossesYearAndAnticipatedIntoCurrentMonth() {
        assertThat(cal.nextPayday(LocalDate.of(2026, 12, 20), 5)).isEqualTo(LocalDate.of(2027, 1, 5));
        // Salário dia 1: o de janeiro/2027 é antecipado para 31/12/2026.
        assertThat(cal.nextPayday(LocalDate.of(2026, 12, 30), 1)).isEqualTo(LocalDate.of(2026, 12, 31));
        // Em 31/12/2026 esse salário "já caiu": o próximo é 01/02/2027 (segunda).
        assertThat(cal.nextPayday(LocalDate.of(2026, 12, 31), 1)).isEqualTo(LocalDate.of(2027, 2, 1));
    }

    @Test
    void previousPaydayIsOnOrBeforeToday() {
        assertThat(cal.previousPayday(LocalDate.of(2026, 3, 5), 5)).isEqualTo(LocalDate.of(2026, 3, 5));
        assertThat(cal.previousPayday(LocalDate.of(2026, 3, 4), 5)).isEqualTo(LocalDate.of(2026, 2, 5));
        assertThat(cal.previousPayday(LocalDate.of(2026, 12, 31), 1)).isEqualTo(LocalDate.of(2026, 12, 31));
        assertThat(cal.previousPayday(LocalDate.of(2026, 1, 3), 31)).isEqualTo(LocalDate.of(2025, 12, 31));
    }

    @Test
    void clampsDayToMonthLength() {
        assertThat(BankingCalendar.clampToMonth(YearMonth.of(2026, 2), 31)).isEqualTo(LocalDate.of(2026, 2, 28));
        assertThat(BankingCalendar.clampToMonth(YearMonth.of(2026, 1), 31)).isEqualTo(LocalDate.of(2026, 1, 31));
    }

    /**
     * Propriedade: para qualquer dia de 2024 a 2032 e qualquer dia de salário, o próximo salário é estritamente
     * futuro (D ≥ 1, nunca zero) e no dia efetivo do salário o horizonte já é o ciclo seguinte (D ≥ 24).
     */
    @Test
    void daysRemainingIsNeverZeroAndPaydayPointsToNextCycle() {
        for (LocalDate today = LocalDate.of(2024, 1, 1); today.isBefore(LocalDate.of(2033, 1, 1));
                today = today.plusDays(1)) {
            for (int payday = 1; payday <= 31; payday++) {
                LocalDate next = cal.nextPayday(today, payday);
                LocalDate previous = cal.previousPayday(today, payday);
                long days = java.time.temporal.ChronoUnit.DAYS.between(today, next);
                assertThat(days).as("today=%s payday=%d", today, payday).isBetween(1L, 35L);
                assertThat(previous).isBeforeOrEqualTo(today);
                assertThat(cal.isBusinessDay(next)).isTrue();
                if (previous.equals(today)) {
                    assertThat(days).as("dia do salário %s payday=%d", today, payday).isGreaterThanOrEqualTo(24L);
                }
            }
        }
    }

    @Test
    void rejectsInvalidPayday() {
        assertThatThrownBy(() -> cal.nextPayday(LocalDate.of(2026, 1, 1), 0))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> cal.previousPayday(LocalDate.of(2026, 1, 1), 32))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
