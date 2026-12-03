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
        <p className="flex flex-wrap gap-x-3 gap-y-1 text-xs text-slate-400">
          <span>Selic <span className="tabular text-slate-200">{formatPercent(ind.selic.value)}</span></span>
          <span>CDI <span className="tabular text-slate-200">{formatPercent(ind.cdi.value)}</span></span>
          <span>IPCA 12 meses <span className="tabular text-slate-200">{formatPercent(ind.ipca12m.value)}</span></span>
          {[ind.selic, ind.cdi, ind.ipca12m].some((i) => i.stale) && (
            <span className="font-medium text-amber-300">(último valor conhecido, de {formatShortDate(ind.selic.referenceDate)})</span>
          )}
        </p>
      )}
    </div>
  );
}
