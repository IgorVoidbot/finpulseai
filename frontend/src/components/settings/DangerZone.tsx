import { useMutation } from '@tanstack/react-query';
import { AlertOctagon, Trash2 } from 'lucide-react';
import { useState } from 'react';
import { useNavigate } from 'react-router';
import { ApiError } from '../../api/client';
import { meApi } from '../../api/endpoints';
import { useAuth } from '../../auth/AuthContext';
import { Alert } from '../ui/Alert';
import { Button } from '../ui/Button';
import { Modal } from '../ui/Modal';
import { TextField } from '../ui/TextField';

export const CONFIRM_WORD = 'EXCLUIR';

/** LGPD: exclusão definitiva da conta (DELETE /me). Exige digitar EXCLUIR; depois do 204 encerra a sessão. */
export function DangerZone() {
  const { logout } = useAuth();
  const navigate = useNavigate();
  const [open, setOpen] = useState(false);
  const [typed, setTyped] = useState('');

  const remove = useMutation({
    mutationFn: meApi.remove,
    onSuccess: () => {
      logout('Sua conta e todos os seus dados foram excluídos.');
      navigate('/entrar', { replace: true });
    },
  });

  const close = () => { setOpen(false); setTyped(''); remove.reset(); };

  return (
    <section aria-labelledby="danger-title" className="rounded-2xl border border-rose-400/25 bg-rose-950/20 p-4 sm:p-6">
      <h2 id="danger-title" className="flex items-center gap-2 text-base font-semibold text-rose-100">
        <AlertOctagon className="size-5 text-rose-300" aria-hidden /> Zona de perigo
      </h2>
      <p className="mt-1 text-sm text-slate-300">
        Exclui sua conta e todos os dados financeiros (contas, transações, contas fixas, aportes). Não dá para desfazer.
      </p>
      <Button variant="danger" className="mt-4" onClick={() => setOpen(true)}>
        <Trash2 className="size-4" aria-hidden /> Excluir minha conta
      </Button>

      {open && (
        <Modal title="Excluir minha conta" onClose={close}>
          <form onSubmit={(e) => { e.preventDefault(); if (typed === CONFIRM_WORD) remove.mutate(); }} className="space-y-4">
            <Alert tone="warning" title="Ação definitiva">
              Todos os seus dados serão apagados agora e você sairá do FinPulse.
            </Alert>
            <TextField label={`Digite ${CONFIRM_WORD} para confirmar`} value={typed} autoComplete="off" autoCapitalize="characters"
              onChange={(e) => setTyped(e.target.value)} />
            {remove.isError && (
              <Alert tone="danger">{remove.error instanceof ApiError ? remove.error.message : 'Não foi possível excluir agora.'}</Alert>
            )}
            <div className="flex gap-2">
              <Button type="button" variant="secondary" onClick={close}>Cancelar</Button>
              <Button type="submit" variant="danger" block disabled={typed !== CONFIRM_WORD} loading={remove.isPending}>
                Excluir definitivamente
              </Button>
            </div>
          </form>
        </Modal>
      )}
    </section>
  );
}
