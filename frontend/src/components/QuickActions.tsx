import { useQuery } from '@tanstack/react-query';
import { FileUp, Plus } from 'lucide-react';
import { useState } from 'react';
import { accountsApi } from '../api/endpoints';
import { ImportForm } from './ImportForm';
import { QuickEntryForm } from './QuickEntryForm';
import { Button } from './ui/Button';
import { Modal } from './ui/Modal';

/** Ações rápidas ("+ Lançar" e "Importar extrato"), reaproveitadas no Início e em Transações. */
export function QuickActions({ onSaved }: { onSaved: (message: string) => void }) {
  const accounts = useQuery({ queryKey: ['accounts'], queryFn: accountsApi.list });
  const [modal, setModal] = useState<'entry' | 'import' | null>(null);
  const ready = Boolean(accounts.data?.length);

  return (
    <>
      <div className="flex gap-2">
        <Button variant="secondary" onClick={() => setModal('import')} disabled={!ready}>
          <FileUp className="size-4" aria-hidden /> Importar extrato
        </Button>
        <Button onClick={() => setModal('entry')} disabled={!ready}>
          <Plus className="size-4" aria-hidden /> Lançar
        </Button>
      </div>
      {modal === 'entry' && accounts.data && (
        <Modal title="Lançar gasto ou entrada" onClose={() => setModal(null)}>
          <QuickEntryForm accounts={accounts.data} onDone={() => { setModal(null); onSaved('Lançamento salvo.'); }} />
        </Modal>
      )}
      {modal === 'import' && accounts.data && (
        <Modal title="Importar extrato" onClose={() => setModal(null)}>
          <ImportForm accounts={accounts.data} />
        </Modal>
      )}
    </>
  );
}
