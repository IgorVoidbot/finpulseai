import { RefreshCw } from 'lucide-react';
import { Button } from './Button';
import { GLASS } from './Card';

/** Bloco de esqueleto escuro com brilho deslizante (parado para quem pede movimento reduzido). */
export function Skeleton({ className = '' }: { className?: string }) {
  return (
    <div aria-hidden className={`animate-shimmer rounded-lg bg-[length:200%_100%]
      bg-gradient-to-r from-white/[0.04] via-white/[0.09] to-white/[0.04] ${className}`} />
  );
}

export function LoadingCard({ label = 'Carregando…', lines = 3 }: { label?: string; lines?: number }) {
  return (
    <div role="status" aria-label={label} className={`${GLASS} space-y-3 p-5 sm:p-6`}>
      <Skeleton className="h-4 w-1/3" />
      <Skeleton className="h-10 w-2/3" />
      {Array.from({ length: Math.max(1, lines - 2) }, (_, i) => <Skeleton key={i} className="h-4 w-full" />)}
    </div>
  );
}

export function ErrorState({ message, onRetry }: { message: string; onRetry?: () => void }) {
  return (
    <div role="alert" className={`${GLASS} border-rose-400/30 p-5 text-center`}>
      <p className="text-sm text-rose-200">{message}</p>
      {onRetry && (
        <Button variant="secondary" className="mt-3" onClick={onRetry}>
          <RefreshCw className="size-4" aria-hidden /> Tentar de novo
        </Button>
      )}
    </div>
  );
}
