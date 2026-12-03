import { useQuery } from '@tanstack/react-query';
import { useCallback, useState } from 'react';
import { profileApi } from '../api/endpoints';
import { AccountsSettings } from '../components/settings/AccountsSettings';
import { DangerZone } from '../components/settings/DangerZone';
import { ProfileSettings } from '../components/settings/ProfileSettings';
import { ErrorState, LoadingCard } from '../components/ui/States';
import { Toast } from '../components/ui/Toast';

export function SettingsPage() {
  const profile = useQuery({ queryKey: ['profile'], queryFn: profileApi.get });
  const [toast, setToast] = useState<string | null>(null);
  const dismiss = useCallback(() => setToast(null), []);

  return (
    <div className="space-y-6">
      <div>
        <h1 className="text-2xl font-bold tracking-tight text-slate-50">Configurações</h1>
        <p className="text-sm text-slate-400">Perfil, contas e privacidade.</p>
      </div>
      <div className="grid grid-cols-1 gap-6 lg:grid-cols-2 lg:items-start">
        <div className="min-w-0">
          {profile.isPending && <LoadingCard label="Carregando perfil" lines={6} />}
          {profile.isError && <ErrorState message={profile.error.message} onRetry={() => void profile.refetch()} />}
          {/* key: remonta o formulário com os valores salvos quando o perfil muda. */}
          {profile.isSuccess && <ProfileSettings key={JSON.stringify(profile.data)} profile={profile.data} onSaved={setToast} />}
        </div>
        <div className="min-w-0 space-y-6">
          <AccountsSettings onSaved={setToast} />
          <DangerZone />
        </div>
      </div>
      <Toast message={toast} onDismiss={dismiss} />
    </div>
  );
}
