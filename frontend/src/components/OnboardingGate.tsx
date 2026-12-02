import { useQuery } from '@tanstack/react-query';
import type { ReactNode } from 'react';
import { Navigate } from 'react-router';
import { profileApi } from '../api/endpoints';
import { ErrorState, LoadingCard } from './ui/States';

/** Leva ao onboarding quem ainda não informou salário e dia do pagamento. */
export function OnboardingGate({ children }: { children: ReactNode }) {
  const profile = useQuery({ queryKey: ['profile'], queryFn: profileApi.get });
  if (profile.isPending) return <LoadingCard label="Carregando seu perfil" />;
  if (profile.isError) return <ErrorState message={profile.error.message} onRetry={() => void profile.refetch()} />;
  return profile.data.onboardingComplete ? children : <Navigate to="/boas-vindas" replace />;
}
