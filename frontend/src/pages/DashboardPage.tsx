import { useQuery } from '@tanstack/react-query';
import { lazy, Suspense, useCallback, useState } from 'react';
import { cashflowApi, planApi } from '../api/endpoints';
import { InvestmentPlanCard } from '../components/InvestmentPlanCard';
import { QuickActions } from '../components/QuickActions';
import { SafeBalanceCard } from '../components/SafeBalanceCard';
import { ErrorState, LoadingCard } from '../components/ui/States';
import { Toast } from '../components/ui/Toast';

// Recharts é pesado: o simulador carrega sob demanda, sem atrasar o Saldo Livre.
const CompoundSimulatorChart = lazy(() =>
  import('../components/CompoundSimulatorChart').then((m) => ({ default: m.CompoundSimulatorChart })));

export function DashboardPage() {
  const safeBalance = useQuery({ queryKey: ['safe-balance'], queryFn: cashflowApi.safeBalance });
  const plan = useQuery({ queryKey: ['plan'], queryFn: planApi.today });
  const [toast, setToast] = useState<string | null>(null);
  const dismiss = useCallback(() => setToast(null), []);

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-end justify-between gap-3">
        <div>
          <h1 className="text-2xl font-bold tracking-tight text-slate-50">Início</h1>
          <p className="text-sm text-slate-400">Seu Saldo Livre e o plano de aporte de hoje.</p>
        </div>
        <QuickActions onSaved={setToast} />
      </div>

      <div className="grid grid-cols-1 gap-6 lg:grid-cols-2 lg:items-start">
        <div className="min-w-0">
          {safeBalance.isPending && <LoadingCard label="Calculando seu Saldo Livre" lines={6} />}
          {safeBalance.isError && (
            <ErrorState message={safeBalance.error.message} onRetry={() => void safeBalance.refetch()} />
          )}
          {safeBalance.isSuccess && <SafeBalanceCard data={safeBalance.data} />}
        </div>
        <div className="min-w-0">
          {plan.isPending && <LoadingCard label="Montando seu plano" lines={7} />}
          {plan.isError && <ErrorState message={plan.error.message} onRetry={() => void plan.refetch()} />}
          {plan.isSuccess && <InvestmentPlanCard data={plan.data} />}
        </div>
        {plan.isSuccess && (
          <div className="min-w-0 lg:col-span-2">
            <Suspense fallback={<LoadingCard label="Carregando simulador" lines={5} />}>
              <CompoundSimulatorChart initialMonthly={plan.data.simulatedMonthlyContribution}
                initialProjection={plan.data.projection} />
            </Suspense>
          </div>
        )}
      </div>
      <Toast message={toast} onDismiss={dismiss} />
    </div>
  );
}
