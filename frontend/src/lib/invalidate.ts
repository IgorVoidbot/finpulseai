import type { QueryClient } from '@tanstack/react-query';

/** Toda escrita financeira muda o Saldo Livre e o plano: recarrega o que depende disso. */
export async function invalidateFinancialData(queryClient: QueryClient): Promise<void> {
  await Promise.all([
    queryClient.invalidateQueries({ queryKey: ['transactions'] }),
    queryClient.invalidateQueries({ queryKey: ['accounts'] }),
    queryClient.invalidateQueries({ queryKey: ['bills'] }),
    queryClient.invalidateQueries({ queryKey: ['safe-balance'] }),
    queryClient.invalidateQueries({ queryKey: ['plan'] }),
  ]);
}
