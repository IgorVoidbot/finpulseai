import { ChevronRight, Sparkles } from 'lucide-react';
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
    <section aria-labelledby="plan-explanation-title"
      className="mt-5 rounded-xl border border-indigo-400/20 bg-indigo-950/20 shadow-[inset_0_1px_0_rgba(165,180,252,0.06)]">
      <h3 id="plan-explanation-title" className="flex items-center gap-2 px-4 pt-3.5 text-sm font-semibold text-indigo-100">
        <span className="inline-flex size-6 items-center justify-center rounded-lg bg-indigo-400/15 ring-1 ring-indigo-300/25">
          <Sparkles className="size-3.5 text-indigo-200" aria-hidden />
        </span>
        Entenda o plano
      </h3>
      <div className="divide-y divide-indigo-300/10">
        {blocks.map((b, idx) => (
          <details key={b.kind} open={idx === 0} className="group px-4 py-2" data-testid={`explanation-${b.kind}`}>
            <summary className="flex cursor-pointer list-none items-center gap-1.5 py-1 text-sm font-medium text-slate-200
              [&::-webkit-details-marker]:hidden">
              <ChevronRight className="size-4 shrink-0 text-indigo-300/70 transition-transform duration-200 group-open:rotate-90" aria-hidden />
              {b.title}
            </summary>
            <div className="space-y-2 pb-1 pl-5.5 text-sm leading-relaxed text-slate-300">
              {b.paragraphs.map((p, i) => <p key={i}>{p}</p>)}
            </div>
          </details>
        ))}
      </div>
    </section>
  );
}
