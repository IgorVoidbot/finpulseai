import { useQuery } from '@tanstack/react-query';
import { lazy, Suspense } from 'react';
import { cashflowApi, planApi } from '../api/endpoints';
import { InvestmentPlanCard } from '../components/InvestmentPlanCard';
import { SafeBalanceCard } from '../components/SafeBalanceCard';
import { ErrorState, LoadingCard } from '../components/ui/States';

// Recharts é pesado: o simulador carrega sob demanda, sem atrasar o Saldo Livre.
const CompoundSimulatorChart = lazy(() =>
  import('../components/CompoundSimulatorChart').then((m) => ({ default: m.CompoundSimulatorChart })));

export function DashboardPage() {
  const safeBalance = useQuery({ queryKey: ['safe-balance'], queryFn: cashflowApi.safeBalance });
  const plan = useQuery({ queryKey: ['plan'], queryFn: planApi.today });

  return (
    <div className="grid gap-4 lg:grid-cols-2 lg:items-start">
      <div>
        {safeBalance.isPending && <LoadingCard label="Calculando seu Saldo Livre" />}
        {safeBalance.isError && (
          <ErrorState message={safeBalance.error.message} onRetry={() => void safeBalance.refetch()} />
        )}
        {safeBalance.isSuccess && <SafeBalanceCard data={safeBalance.data} />}
      </div>
      <div className="space-y-4">
        {plan.isPending && <LoadingCard label="Montando seu plano" />}
        {plan.isError && <ErrorState message={plan.error.message} onRetry={() => void plan.refetch()} />}
        {plan.isSuccess && <InvestmentPlanCard data={plan.data} />}
        {plan.isSuccess && (
          <Suspense fallback={<LoadingCard label="Carregando simulador" />}>
            <CompoundSimulatorChart initialMonthly={plan.data.simulatedMonthlyContribution}
              initialProjection={plan.data.projection} />
          </Suspense>
        )}
      </div>
    </div>
  );
}
