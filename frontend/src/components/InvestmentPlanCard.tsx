import { useMutation, useQueryClient } from '@tanstack/react-query';
import { CheckCircle2, Coins, PiggyBank } from 'lucide-react';
import { useState } from 'react';
import { ApiError } from '../api/client';
import { planApi } from '../api/endpoints';
import type { ActionablePlan, ContributionItemRequest, PlanItem } from '../api/types';
import { formatBRL, signOf } from '../lib/format';
import { ASSET_CLASS_LABELS, RULE_LABELS } from '../lib/labels';
import { AllocationBar } from './AllocationBar';
import { MarketStatus } from './MarketStatus';
import { PlanExplanation } from './PlanExplanation';
import { Alert } from './ui/Alert';
import { Button } from './ui/Button';
import { Card } from './ui/Card';

function toContribution(items: PlanItem[]): ContributionItemRequest[] {
  return items.map((i) => (i.quantity && i.unitPrice
    ? { ticker: i.ticker, quantity: i.quantity, unitPrice: i.unitPrice }
    : { ticker: i.ticker, amount: i.amount }));
}

/** Proporção só para a barra visual de progresso da reserva (exibição; nenhum valor é calculado no front). */
function progressPercent(part: string, total: string): number {
  // Number() aqui alimenta apenas a largura de uma barra (CSS), nunca um valor exibido ou enviado.
  const p = Number(part);
  const t = Number(total);
  return t > 0 ? Math.min(100, Math.max(0, (p / t) * 100)) : 0;
}

function quantityLabel(i: PlanItem): string | null {
  if (!i.quantity || !i.unitPrice) return null;
  const q = i.quantity.replace(/\.0+$/, '');
  return `${q} ${q === '1' ? 'cota' : 'cotas'} × ${formatBRL(i.unitPrice)}`;
}

const CLASS_ACCENT: Record<PlanItem['assetClass'], string> = {
  RESERVE_LIQUID: 'text-cyan-300', FIXED_INCOME: 'text-emerald-300', EQUITY: 'text-indigo-300', REIT: 'text-amber-300',
};

export function InvestmentPlanCard({ data }: { data: ActionablePlan }) {
  const queryClient = useQueryClient();
  const [confirming, setConfirming] = useState(false);
  const { plan } = data;
  const investedNow = plan.items.length > 0;

  const confirm = useMutation({
    mutationFn: () => planApi.confirm(toContribution(plan.items)),
    onSuccess: async () => {
      setConfirming(false);
      await queryClient.invalidateQueries({ queryKey: ['safe-balance'] });
      await queryClient.invalidateQueries({ queryKey: ['plan'] });
    },
  });

  return (
    <Card title={<span className="flex items-center gap-2"><PiggyBank className="size-5 text-emerald-300" aria-hidden /> Seu plano de hoje</span>}
      action={investedNow ? <span className="text-sm font-semibold text-slate-200 tabular">{formatBRL(plan.amount)}</span> : undefined}>
      {plan.rules.includes('R0_BELOW_MINIMUM') ? (
        // Com explicação, o bloco "Por que este plano?" já diz isso (evita a frase repetida).
        !data.explanation && <p className="text-sm text-slate-300">
          Hoje o Saldo Livre ({formatBRL(plan.amount)}) está abaixo do mínimo para aportar. Tudo bem: deixe na conta e
          veja de novo depois do próximo salário.
        </p>
      ) : (
        <>
          <ul className="flex flex-wrap gap-1.5" aria-label="Regras aplicadas">
            {plan.rules.map((r) => (
              <li key={r} className="rounded-full border border-emerald-400/20 bg-emerald-400/[0.06] px-2.5 py-1 text-xs
                font-medium text-emerald-100">{RULE_LABELS[r]}</li>
            ))}
          </ul>

          <AllocationBar plan={plan} />

          {plan.rules.includes('R1_RESERVE_FIRST') && (
            <div className="mt-4 rounded-xl border border-white/[0.06] bg-white/[0.02] p-3">
              <p className="text-sm text-slate-300">
                Antes de arriscar, garanta sua reserva de emergência: <span className="tabular text-slate-100">{formatBRL(plan.reserveTarget)}</span> (gastos
                essenciais de <span className="tabular">{formatBRL(plan.essentialMonthly)}</span>/mês).
              </p>
              <div className="mt-2.5 h-2 rounded-full bg-white/[0.06]" role="progressbar" aria-label="Reserva de emergência"
                aria-valuetext={`${formatBRL(plan.reserveBalance)} de ${formatBRL(plan.reserveTarget)}`}>
                <div className="h-2 rounded-full bg-gradient-to-r from-emerald-400 to-cyan-400"
                  style={{ width: `${progressPercent(plan.reserveBalance, plan.reserveTarget)}%` }} />
              </div>
              {signOf(plan.reserveGapAfter) > 0 && (
                <p className="mt-1.5 text-xs text-slate-400">Depois deste aporte, faltarão <span className="tabular">{formatBRL(plan.reserveGapAfter)}</span>.</p>
              )}
            </div>
          )}

          <ul className="mt-4 divide-y divide-white/[0.06]" aria-label="Itens do plano">
            {plan.items.map((i) => (
              <li key={i.ticker} className="py-3">
                <div className="flex items-start justify-between gap-3">
                  <div className="min-w-0">
                    <p className={`text-[11px] font-semibold uppercase tracking-wider ${CLASS_ACCENT[i.assetClass]}`}>
                      {ASSET_CLASS_LABELS[i.assetClass]}
                    </p>
                    <p className="font-semibold text-slate-50">
                      {i.name} <span className="text-xs font-normal text-slate-400">({i.ticker}, exemplo)</span>
                    </p>
                    <p className="mt-0.5 text-xs text-slate-400">{i.description}</p>
                    {quantityLabel(i) && (
                      <p className="mt-1 text-xs text-slate-300 tabular">
                        {quantityLabel(i)}
                        {i.priceStale && <span className="ml-1 font-sans font-medium text-amber-300">(preço desatualizado)</span>}
                      </p>
                    )}
                  </div>
                  <p className="shrink-0 font-semibold text-slate-50 tabular">{formatBRL(i.amount)}</p>
                </div>
              </li>
            ))}
          </ul>

          {signOf(plan.leftover) > 0 && (
            <div className="mt-2 rounded-xl border border-cyan-400/15 bg-cyan-400/[0.04] p-3">
              <p className="flex items-center gap-1.5 text-xs font-semibold uppercase tracking-wider text-cyan-200">
                <Coins className="size-3.5" aria-hidden /> Sobra das cotas inteiras
              </p>
              <p className="mt-1 text-sm text-slate-300">
                {formatBRL(plan.leftover)} ficam em liquidez diária{plan.leftoverTicker ? ` (${plan.leftoverTicker})` : ''}
                {plan.accumulatingFor.length > 0 && <>, juntando para {plan.accumulatingFor.join(', ')}</>}.
              </p>
            </div>
          )}
        </>
      )}

      <PlanExplanation explanation={data.explanation} />

      <div className="mt-4"><MarketStatus market={data.market} /></div>

      {confirm.isSuccess && <div className="mt-4"><Alert tone="success">Aporte registrado! Seu Saldo Livre foi atualizado.</Alert></div>}
      {confirm.isError && (
        <div className="mt-4">
          <Alert tone="danger">{confirm.error instanceof ApiError ? confirm.error.message : 'Não foi possível registrar.'}</Alert>
        </div>
      )}

      {investedNow && !confirm.isSuccess && (
        <div className="mt-5">
          {confirming ? (
            <div className="rounded-xl border border-emerald-400/20 bg-emerald-400/[0.05] p-3">
              <p className="text-sm text-slate-200">
                Confirma que você já aplicou {plan.items.length === 1 ? 'o item acima' : `os ${plan.items.length} itens acima`} na sua
                corretora/banco? Vamos debitar o valor da sua conta corrente.
              </p>
              <div className="mt-3 flex gap-2">
                <Button variant="secondary" onClick={() => setConfirming(false)}>Cancelar</Button>
                <Button block loading={confirm.isPending} onClick={() => confirm.mutate()}>
                  <CheckCircle2 className="size-4" aria-hidden /> Confirmar
                </Button>
              </div>
            </div>
          ) : (
            <Button block onClick={() => setConfirming(true)}>Já investi esse valor</Button>
          )}
        </div>
      )}

      <p className="mt-5 border-t border-white/[0.06] pt-3 text-xs leading-relaxed text-slate-400" data-testid="disclaimer">
        {data.disclaimer}
      </p>
    </Card>
  );
}
