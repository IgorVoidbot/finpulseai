package com.finpulse.config;

import com.finpulse.shared.time.BankingCalendar;
import java.time.Clock;
import java.time.ZoneId;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** "Hoje" do sistema vem de um {@link Clock} injetável no fuso de Brasília, nunca de {@code LocalDate.now()}. */
@Configuration
public class TimeConfig {

    public static final ZoneId BRAZIL = ZoneId.of("America/Sao_Paulo");

    @Bean
    Clock clock() {
        return Clock.system(BRAZIL);
    }

    @Bean
    BankingCalendar bankingCalendar() {
        return new BankingCalendar();
    }
}
