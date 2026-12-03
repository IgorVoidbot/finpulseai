import { useQuery } from '@tanstack/react-query';
import type { ReactNode } from 'react';
import { Navigate } from 'react-router';
import { profileApi } from '../api/endpoints';
import { ErrorState, LoadingCard } from './ui/States';

/**
 * Leva ao onboarding quem ainda não informou salário e dia do pagamento.
 * Só redireciona com um perfil confirmado pelo servidor: se o "incompleto" vier do cache e estiver sendo
 * revalidado, espera a resposta (evita mandar de volta ao onboarding quem acabou de concluí-lo).
 */
export function OnboardingGate({ children }: { children: ReactNode }) {
  const profile = useQuery({ queryKey: ['profile'], queryFn: profileApi.get });
  if (profile.isPending) return <LoadingCard label="Carregando seu perfil" />;
  if (profile.isError) return <ErrorState message={profile.error.message} onRetry={() => void profile.refetch()} />;
  if (profile.data.onboardingComplete) return children;
  if (profile.isFetching) return <LoadingCard label="Carregando seu perfil" />;
  return <Navigate to="/boas-vindas" replace />;
}
