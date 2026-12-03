import type { QueryClient } from '@tanstack/react-query';

/**
 * Toda escrita financeira muda o Saldo Livre e o plano: recarrega o que depende disso. Queries na tela refazem
 * a busca na hora (o Início reflete um lançamento sem F5); as demais ficam marcadas e refazem ao abrir.
 */
export const FINANCIAL_QUERY_KEYS = ['transactions', 'accounts', 'bills', 'safe-balance', 'plan', 'simulation'] as const;

export async function invalidateFinancialData(queryClient: QueryClient): Promise<void> {
  await Promise.all(FINANCIAL_QUERY_KEYS.map((key) => queryClient.invalidateQueries({ queryKey: [key] })));
}
