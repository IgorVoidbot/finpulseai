import { ChevronRight, Lightbulb } from 'lucide-react';
import type { Explanation } from '../api/types';

/**
 * Os 3 blocos da explicação do plano (Por que este plano? · O que cada item faz? · Riscos e liquidez).
 * Os textos vêm prontos do backend (templates determinísticos ou reescrita validada): aqui só exibimos.
 * O primeiro bloco já vem aberto; os outros abrem com um toque (`<details>` nativo, acessível por teclado).
 */
export function PlanExplanation({ explanation }: { explanation: Explanation | null | undefined }) {
  const blocks = explanation?.blocks.filter((b) => b.paragraphs.length > 0) ?? [];
  if (blocks.length === 0) return null;

  return (
    <section aria-labelledby="plan-explanation-title" className="mt-4 rounded-xl border border-slate-200">
      <h3 id="plan-explanation-title" className="flex items-center gap-2 px-3 pt-3 text-sm font-semibold text-slate-900">
        <Lightbulb className="size-4 text-brand-700" aria-hidden /> Entenda o plano
      </h3>
      <div className="divide-y divide-slate-100">
        {blocks.map((b, idx) => (
          <details key={b.kind} open={idx === 0} className="group px-3 py-2" data-testid={`explanation-${b.kind}`}>
            <summary className="flex cursor-pointer list-none items-center gap-1 py-1 text-sm font-medium text-slate-800 [&::-webkit-details-marker]:hidden">
              <ChevronRight className="size-4 shrink-0 text-slate-400 transition-transform group-open:rotate-90" aria-hidden />
              {b.title}
            </summary>
            <div className="space-y-2 pb-1 pl-5 text-sm leading-relaxed text-slate-700">
              {b.paragraphs.map((p, i) => <p key={i}>{p}</p>)}
            </div>
          </details>
        ))}
      </div>
    </section>
  );
}
