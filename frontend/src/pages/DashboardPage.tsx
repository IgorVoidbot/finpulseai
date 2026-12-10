import { useQuery } from '@tanstack/react-query';
import { PiggyBank, RefreshCw } from 'lucide-react';
import { lazy, type ReactNode, Suspense, useCallback, useState } from 'react';
import { cashflowApi, planApi } from '../api/endpoints';
import { isActionablePlan, type PlanResponse, type SafeBalanceBreakdown } from '../api/types';
import { InvestmentPlanCard } from '../components/InvestmentPlanCard';
import { QuickActions } from '../components/QuickActions';
import { SafeBalanceCard } from '../components/SafeBalanceCard';
import { Button } from '../components/ui/Button';
import { Card } from '../components/ui/Card';
import { ErrorState, LoadingCard } from '../components/ui/States';
import { Toast } from '../components/ui/Toast';

// Recharts é pesado: o simulador carrega sob demanda, sem atrasar o Saldo Livre.
const CompoundSimulatorChart = lazy(() =>
  import('../components/CompoundSimulatorChart').then((m) => ({ default: m.CompoundSimulatorChart })));

/** Valor inicial genérico do simulador quando não há plano: sem relação com o Saldo Livre (PRD §12.2). */
const GENERIC_MONTHLY = '100.00';

/** Lugar do plano enquanto o Saldo Livre não pode ser calculado: nada de valor, só o que vem depois. */
function PlanPlaceholder() {
  return (
    <Card aria-labelledby="plan-placeholder-title">
      <p id="plan-placeholder-title" className="flex items-center gap-2 text-base font-semibold text-slate-100">
        <PiggyBank className="size-5 text-cyan-300" aria-hidden /> Seu plano de hoje
      </p>
      <p className="mt-3 text-sm leading-relaxed text-slate-300">
        Seu plano aparece aqui assim que o Saldo Livre puder ser calculado: quanto vai para a reserva de emergência
        primeiro e por quê.
      </p>
    </Card>
  );
}

/**
 * O plano foi calculado sobre o Saldo Livre exibido? O plano traz o resumo do Saldo Livre que o gerou: mesmo valor
 * (string decimal da API, comparada como texto), mesma data e mesmo estado. Valor igual não basta sozinho (a reserva
 * muda o plano sem mudar o Saldo Livre); por isso o plano também precisa não estar sendo atualizado.
 */
function planMatches(p: PlanResponse, b: SafeBalanceBreakdown): boolean {
  return p.today === b.today && p.safeBalance.status === b.status && p.safeBalance.safeToInvest === b.safeToInvest;
}

type PlanState = 'loading' | 'error' | 'updating' | 'diverged' | 'waiting-balance' | 'ready';

function PlanStatusCard({ children }: { children: ReactNode }) {
  return (
    <Card aria-labelledby="plan-status-title">
      <p id="plan-status-title" className="flex items-center gap-2 text-base font-semibold text-slate-100">
        <PiggyBank className="size-5 text-cyan-300" aria-hidden /> Seu plano de hoje
      </p>
      {children}
    </Card>
  );
}

export function DashboardPage() {
  const safeBalance = useQuery({ queryKey: ['safe-balance'], queryFn: cashflowApi.safeBalance });
  const plan = useQuery({ queryKey: ['plan'], queryFn: planApi.today });
  const [toast, setToast] = useState<string | null>(null);
  const dismiss = useCallback(() => setToast(null), []);

  // Saldo Livre e plano são buscados em separado: o Saldo Livre aparece assim que chega, mas o plano anterior (em
  // cache) nunca fica na tela nem confirmável enquanto não corresponder ao Saldo Livre exibido.
  let planState: PlanState;
  if (plan.isPending) planState = 'loading';
  else if (plan.isError) planState = 'error';
  else if (safeBalance.isPending) planState = 'loading';
  else if (plan.isFetching || safeBalance.isFetching) planState = 'updating';
  else if (!safeBalance.isSuccess) planState = 'waiting-balance';
  else if (!planMatches(plan.data, safeBalance.data)) planState = 'diverged';
  else planState = 'ready';
  const retryBoth = () => { void safeBalance.refetch(); void plan.refetch(); };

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
          {planState === 'loading' && <LoadingCard label="Montando seu plano" lines={7} />}
          {planState === 'error' && plan.error && (
            <ErrorState message={plan.error.message} onRetry={() => void plan.refetch()} />
          )}
          {planState === 'updating' && (
            <PlanStatusCard>
              <p role="status" className="mt-3 text-sm leading-relaxed text-slate-300">
                Atualizando seu plano para o Saldo Livre de agora…
              </p>
            </PlanStatusCard>
          )}
          {planState === 'waiting-balance' && (
            <PlanStatusCard>
              <p className="mt-3 text-sm leading-relaxed text-slate-300">
                O plano depende do Saldo Livre, que não pôde ser carregado. Tente de novo no cartão ao lado.
              </p>
            </PlanStatusCard>
          )}
          {planState === 'diverged' && (
            <PlanStatusCard>
              <p role="alert" className="mt-3 text-sm leading-relaxed text-slate-300">
                Este plano não corresponde ao Saldo Livre exibido. Atualize para ver o plano de agora.
              </p>
              <Button variant="secondary" className="mt-3" onClick={retryBoth}>
                <RefreshCw className="size-4" aria-hidden /> Tentar de novo
              </Button>
            </PlanStatusCard>
          )}
          {planState === 'ready' && plan.data
            && (isActionablePlan(plan.data) ? <InvestmentPlanCard data={plan.data} /> : <PlanPlaceholder />)}
        </div>
        {planState === 'ready' && plan.data && (
          <div className="min-w-0 lg:col-span-2">
            <Suspense fallback={<LoadingCard label="Carregando simulador" lines={5} />}>
              {/* Sem plano (Saldo Livre indeterminado), o simulador começa num valor genérico e busca a projeção. */}
              {isActionablePlan(plan.data) ? (
                <CompoundSimulatorChart key="plan" initialMonthly={plan.data.simulatedMonthlyContribution}
                  initialProjection={plan.data.projection} />
              ) : (
                <CompoundSimulatorChart key="generic" initialMonthly={GENERIC_MONTHLY} initialProjection={null} />
              )}
            </Suspense>
          </div>
        )}
      </div>
      <Toast message={toast} onDismiss={dismiss} />
    </div>
  );
}
