/** Data de hoje no fuso de Brasília em ISO (yyyy-mm-dd), independente do fuso do aparelho. */
export function todayInBrazil(now: Date = new Date()): string {
  return new Intl.DateTimeFormat('en-CA', { timeZone: 'America/Sao_Paulo', year: 'numeric', month: '2-digit', day: '2-digit' })
    .format(now);
}

/** Instante ISO ("2026-03-10T02:30:00Z") → dia civil em Brasília ("2026-03-09"). */
export function brazilDayOf(instant: string): string {
  return todayInBrazil(new Date(instant));
}
