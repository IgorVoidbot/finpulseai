import { useMutation, useQueryClient } from '@tanstack/react-query';
import { CheckCircle2, PiggyBank } from 'lucide-react';
import { useState } from 'react';
import { ApiError } from '../api/client';
import { planApi } from '../api/endpoints';
import type { ContributionItemRequest, PlanItem, PlanResponse } from '../api/types';
import { formatBRL, signOf } from '../lib/format';
import { ASSET_CLASS_LABELS, RULE_LABELS } from '../lib/labels';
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

export function InvestmentPlanCard({ data }: { data: PlanResponse }) {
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
    <Card title={<span className="flex items-center gap-2"><PiggyBank className="size-5 text-brand-700" aria-hidden /> Seu plano de hoje</span>}>
      {plan.rules.includes('R0_BELOW_MINIMUM') ? (
        // Com explicação, o bloco "Por que este plano?" já diz isso (evita a frase repetida).
        !data.explanation && <p className="text-sm text-slate-700">
          Hoje o Saldo Livre ({formatBRL(plan.amount)}) está abaixo do mínimo para aportar. Tudo bem: deixe na conta e
          veja de novo depois do próximo salário.
        </p>
      ) : (
        <>
          <ul className="flex flex-wrap gap-1.5" aria-label="Regras aplicadas">
            {plan.rules.map((r) => (
              <li key={r} className="rounded-full bg-brand-50 px-2.5 py-1 text-xs font-medium text-brand-800">{RULE_LABELS[r]}</li>
            ))}
          </ul>

          {plan.rules.includes('R1_RESERVE_FIRST') && (
            <div className="mt-4 rounded-xl bg-slate-50 p-3">
              <p className="text-sm text-slate-700">
                Antes de arriscar, garanta sua reserva de emergência: {formatBRL(plan.reserveTarget)} (gastos essenciais de
                {' '}{formatBRL(plan.essentialMonthly)}/mês).
              </p>
              <div className="mt-2 h-2 rounded-full bg-slate-200" role="progressbar" aria-label="Reserva de emergência"
                aria-valuetext={`${formatBRL(plan.reserveBalance)} de ${formatBRL(plan.reserveTarget)}`}>
                <div className="h-2 rounded-full bg-brand-600" style={{ width: `${progressPercent(plan.reserveBalance, plan.reserveTarget)}%` }} />
              </div>
              {signOf(plan.reserveGapAfter) > 0 && (
                <p className="mt-1 text-xs text-slate-600">Depois deste aporte, faltarão {formatBRL(plan.reserveGapAfter)}.</p>
              )}
            </div>
          )}

          <ul className="mt-4 divide-y divide-slate-100" aria-label="Itens do plano">
            {plan.items.map((i) => (
              <li key={i.ticker} className="py-3">
                <div className="flex items-start justify-between gap-3">
                  <div>
                    <p className="text-xs font-medium uppercase tracking-wide text-slate-500">{ASSET_CLASS_LABELS[i.assetClass]}</p>
                    <p className="font-semibold text-slate-900">
                      {i.name} <span className="text-xs font-normal text-slate-500">({i.ticker}, exemplo)</span>
                    </p>
                    <p className="mt-0.5 text-xs text-slate-600">{i.description}</p>
                    {quantityLabel(i) && (
                      <p className="mt-1 text-xs text-slate-700 tabular">
                        {quantityLabel(i)}
                        {i.priceStale && <span className="ml-1 font-medium text-amber-700">(preço desatualizado)</span>}
                      </p>
                    )}
                  </div>
                  <p className="shrink-0 font-semibold tabular">{formatBRL(i.amount)}</p>
                </div>
              </li>
            ))}
          </ul>

          {signOf(plan.leftover) > 0 && (
            <p className="mt-2 rounded-xl bg-slate-50 p-3 text-sm text-slate-700">
              {formatBRL(plan.leftover)} ficam em liquidez diária{plan.leftoverTicker ? ` (${plan.leftoverTicker})` : ''}
              {plan.accumulatingFor.length > 0 && <>, juntando para {plan.accumulatingFor.join(', ')}</>}.
            </p>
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
        <div className="mt-4">
          {confirming ? (
            <div className="rounded-xl bg-brand-50 p-3">
              <p className="text-sm text-slate-800">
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

      <p className="mt-4 text-xs leading-relaxed text-slate-500" data-testid="disclaimer">{data.disclaimer}</p>
    </Card>
  );
}
