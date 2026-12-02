package com.finpulse.shared.time;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.MonthDay;
import java.time.YearMonth;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Calendário bancário nacional (Java puro, sem estado global de data: "hoje" é sempre parâmetro).
 *
 * <p>Feriados sem expediente bancário considerados: 01/01, Carnaval (segunda e terça), Sexta-feira Santa,
 * 21/04, 01/05, Corpus Christi, 07/09, 12/10, 02/11, 15/11, 20/11 (Lei 14.759/2023, a partir de 2024) e 25/12.
 * Feriados estaduais/municipais não são considerados (limitação documentada no PRD §11).
 *
 * <p>Regra do salário (PRD §4.1): dia do pagamento maior que o tamanho do mês → último dia do mês; se cair em
 * fim de semana ou feriado → antecipa para o dia útil anterior.
 */
public final class BankingCalendar {

    private static final Set<MonthDay> FIXED_HOLIDAYS = Set.of(
            MonthDay.of(1, 1), MonthDay.of(4, 21), MonthDay.of(5, 1), MonthDay.of(9, 7), MonthDay.of(10, 12),
            MonthDay.of(11, 2), MonthDay.of(11, 15), MonthDay.of(12, 25));
    private static final MonthDay CONSCIENCIA_NEGRA = MonthDay.of(11, 20);
    private static final int CONSCIENCIA_NEGRA_SINCE = 2024;

    private final Map<Integer, Set<LocalDate>> holidaysByYear = new ConcurrentHashMap<>();

    public boolean isHoliday(LocalDate date) {
        return holidays(date.getYear()).contains(date);
    }

    public boolean isBusinessDay(LocalDate date) {
        DayOfWeek dow = date.getDayOfWeek();
        return dow != DayOfWeek.SATURDAY && dow != DayOfWeek.SUNDAY && !isHoliday(date);
    }

    /** O próprio dia, se for útil; senão o dia útil imediatamente anterior. */
    public LocalDate onOrBeforeBusinessDay(LocalDate date) {
        LocalDate d = date;
        while (!isBusinessDay(d)) {
            d = d.minusDays(1);
        }
        return d;
    }

    /** Data efetiva do salário no mês: dia limitado ao fim do mês e antecipado para dia útil. */
    public LocalDate effectivePayday(YearMonth month, int payday) {
        return onOrBeforeBusinessDay(clampToMonth(month, payday));
    }

    /**
     * Próximo salário estritamente depois de {@code today}. Se hoje é o dia efetivo do salário, assume que ele já
     * entrou no saldo e devolve o do mês seguinte.
     */
    public LocalDate nextPayday(LocalDate today, int payday) {
        validatePayday(payday);
        YearMonth month = YearMonth.from(today);
        while (true) {
            LocalDate candidate = effectivePayday(month, payday);
            if (candidate.isAfter(today)) {
                return candidate;
            }
            month = month.plusMonths(1);
        }
    }

    /** Último salário em ou antes de {@code today}: início do ciclo atual. */
    public LocalDate previousPayday(LocalDate today, int payday) {
        validatePayday(payday);
        YearMonth month = YearMonth.from(today).plusMonths(1);
        while (true) {
            LocalDate candidate = effectivePayday(month, payday);
            if (!candidate.isAfter(today)) {
                return candidate;
            }
            month = month.minusMonths(1);
        }
    }

    /** Dia do mês limitado ao último dia daquele mês (ex.: 31 em fevereiro → 28/29). */
    public static LocalDate clampToMonth(YearMonth month, int day) {
        return month.atDay(Math.min(day, month.lengthOfMonth()));
    }

    /** Domingo de Páscoa (algoritmo anônimo gregoriano de Meeus/Jones/Butcher). */
    public static LocalDate easterSunday(int year) {
        int a = year % 19;
        int b = year / 100;
        int c = year % 100;
        int d = b / 4;
        int e = b % 4;
        int f = (b + 8) / 25;
        int g = (b - f + 1) / 3;
        int h = (19 * a + b - d - g + 15) % 30;
        int i = c / 4;
        int k = c % 4;
        int l = (32 + 2 * e + 2 * i - h - k) % 7;
        int m = (a + 11 * h + 22 * l) / 451;
        int month = (h + l - 7 * m + 114) / 31;
        int day = ((h + l - 7 * m + 114) % 31) + 1;
        return LocalDate.of(year, month, day);
    }

    public Set<LocalDate> holidays(int year) {
        return holidaysByYear.computeIfAbsent(year, BankingCalendar::computeHolidays);
    }

    private static Set<LocalDate> computeHolidays(int year) {
        Set<LocalDate> set = new HashSet<>();
        for (MonthDay md : FIXED_HOLIDAYS) {
            set.add(md.atYear(year));
        }
        if (year >= CONSCIENCIA_NEGRA_SINCE) {
            set.add(CONSCIENCIA_NEGRA.atYear(year));
        }
        LocalDate easter = easterSunday(year);
        set.add(easter.minusDays(48)); // segunda de Carnaval
        set.add(easter.minusDays(47)); // terça de Carnaval
        set.add(easter.minusDays(2));  // Sexta-feira Santa
        set.add(easter.plusDays(60));  // Corpus Christi
        return Set.copyOf(set);
    }

    private static void validatePayday(int payday) {
        if (payday < 1 || payday > 31) {
            throw new IllegalArgumentException("dia de pagamento deve estar entre 1 e 31: " + payday);
        }
    }
}
