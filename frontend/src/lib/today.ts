/** Data de hoje no fuso de Brasília em ISO (yyyy-mm-dd), independente do fuso do aparelho. */
export function todayInBrazil(now: Date = new Date()): string {
  return new Intl.DateTimeFormat('en-CA', { timeZone: 'America/Sao_Paulo', year: 'numeric', month: '2-digit', day: '2-digit' })
    .format(now);
}
