import { RefreshCw } from 'lucide-react';
import { Button } from './Button';

export function Skeleton({ className = '' }: { className?: string }) {
  return <div className={`animate-pulse rounded-lg bg-slate-200 ${className}`} aria-hidden />;
}

export function LoadingCard({ label = 'Carregando…' }: { label?: string }) {
  return (
    <div role="status" aria-label={label} className="space-y-3 rounded-2xl bg-white p-5 ring-1 ring-slate-200">
      <Skeleton className="h-4 w-1/3" />
      <Skeleton className="h-10 w-2/3" />
      <Skeleton className="h-4 w-full" />
    </div>
  );
}

export function ErrorState({ message, onRetry }: { message: string; onRetry?: () => void }) {
  return (
    <div role="alert" className="rounded-2xl bg-white p-5 text-center ring-1 ring-red-200">
      <p className="text-sm text-red-700">{message}</p>
      {onRetry && (
        <Button variant="secondary" className="mt-3" onClick={onRetry}>
          <RefreshCw className="size-4" aria-hidden /> Tentar de novo
        </Button>
      )}
    </div>
  );
}
