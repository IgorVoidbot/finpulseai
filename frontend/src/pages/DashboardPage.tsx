import { useQuery } from '@tanstack/react-query';
import { cashflowApi } from '../api/endpoints';
import { SafeBalanceCard } from '../components/SafeBalanceCard';
import { ErrorState, LoadingCard } from '../components/ui/States';

export function DashboardPage() {
  const safeBalance = useQuery({ queryKey: ['safe-balance'], queryFn: cashflowApi.safeBalance });

  return (
    <div className="grid gap-4 lg:grid-cols-2 lg:items-start">
      <div>
        {safeBalance.isPending && <LoadingCard label="Calculando seu Saldo Livre" />}
        {safeBalance.isError && (
          <ErrorState message={safeBalance.error.message} onRetry={() => void safeBalance.refetch()} />
        )}
        {safeBalance.isSuccess && <SafeBalanceCard data={safeBalance.data} />}
      </div>
    </div>
  );
}
