import type { MarketInfo } from '../api/types';
import { formatPercent, formatShortDate } from '../lib/format';
import { Alert } from './ui/Alert';

/** Indicadores usados no cálculo e qualquer degradação do mercado (BCB fora, cotações antigas ou ausentes). */
export function MarketStatus({ market }: { market: MarketInfo }) {
  const ind = market.indicators;
  return (
    <div className="space-y-2">
      {market.warning && <Alert tone="warning" title="Dados de mercado limitados">{market.warning}</Alert>}
      {market.staleQuotes.length > 0 && (
        <Alert tone="info" title="Cotações desatualizadas">
          Usando o último preço conhecido de {market.staleQuotes.join(', ')}. Confira o preço na corretora antes de comprar.
        </Alert>
      )}
      {ind && (
        <p className="text-xs text-slate-500">
          Selic {formatPercent(ind.selic.value)} · CDI {formatPercent(ind.cdi.value)} · IPCA 12 meses {formatPercent(ind.ipca12m.value)}
          {[ind.selic, ind.cdi, ind.ipca12m].some((i) => i.stale) && (
            <span className="ml-1 font-medium text-amber-700">(último valor conhecido, de {formatShortDate(ind.selic.referenceDate)})</span>
          )}
        </p>
      )}
    </div>
  );
}
