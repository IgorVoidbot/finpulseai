import type { ReactNode } from 'react';
import { Brand } from './ui/Brand';
import { GLASS } from './ui/Card';

/** Tela de entrada: cartão de vidro centralizado sobre uma malha luminosa. */
export function AuthLayout({ children, wide = false }: { children: ReactNode; wide?: boolean }) {
  return (
    <div className="relative flex min-h-dvh items-center justify-center overflow-hidden px-4 py-10">
      <div aria-hidden className="pointer-events-none absolute inset-0">
        <div className="absolute top-[-10%] left-[-10%] size-[32rem] rounded-full bg-emerald-500/20 blur-[120px]" />
        <div className="absolute right-[-12%] bottom-[-15%] size-[34rem] rounded-full bg-cyan-500/15 blur-[130px]" />
        <div className="absolute top-1/3 left-1/2 size-[22rem] -translate-x-1/2 rounded-full bg-indigo-500/10 blur-[110px]" />
      </div>
      <main className={`relative w-full ${wide ? 'max-w-lg' : 'max-w-md'}`}>
        <div className="mb-6 flex justify-center"><Brand size="lg" /></div>
        <div className={`${GLASS} animate-rise p-6 shadow-2xl shadow-black/40 sm:p-8`}>{children}</div>
      </main>
    </div>
  );
}
