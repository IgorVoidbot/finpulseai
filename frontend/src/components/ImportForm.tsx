import { useMutation, useQueryClient } from '@tanstack/react-query';
import { FileUp } from 'lucide-react';
import { type FormEvent, useState } from 'react';
import { ApiError } from '../api/client';
import { transactionsApi } from '../api/endpoints';
import type { Account, ImportResult } from '../api/types';
import { invalidateFinancialData } from '../lib/invalidate';
import { Alert } from './ui/Alert';
import { Button } from './ui/Button';
import { SelectField } from './ui/SelectField';

/** Upload de extrato CSV/OFX. O arquivo é processado e descartado no servidor (PRD §7). */
export function ImportForm({ accounts }: { accounts: Account[] }) {
  const queryClient = useQueryClient();
  const usable = accounts.filter((a) => a.type !== 'INVESTMENT');
  const [accountId, setAccountId] = useState(usable[0]?.id ?? '');
  const [file, setFile] = useState<File | null>(null);
  const [fileError, setFileError] = useState<string | null>(null);

  const upload = useMutation({
    mutationFn: () => transactionsApi.import(accountId, file as File),
    onSuccess: () => invalidateFinancialData(queryClient),
  });

  function submit(e: FormEvent) {
    e.preventDefault();
    if (!file) {
      setFileError('Escolha um arquivo .csv ou .ofx.');
      return;
    }
    setFileError(null);
    upload.mutate();
  }

  const result: ImportResult | undefined = upload.data;
  const error = upload.error instanceof ApiError ? upload.error : null;

  return (
    <form onSubmit={submit} noValidate className="space-y-4">
      <SelectField label="Conta do extrato" value={accountId} onChange={(e) => setAccountId(e.target.value)}
        options={usable.map((a) => ({ value: a.id, label: a.name }))} />
      <div>
        <label htmlFor="statement-file" className="mb-1.5 block text-sm font-medium text-slate-300">Arquivo</label>
        <input id="statement-file" type="file" accept=".csv,.ofx,text/csv,application/x-ofx"
          aria-invalid={fileError ? true : undefined}
          onChange={(e) => { setFile(e.target.files?.[0] ?? null); upload.reset(); }}
          className="block w-full text-sm text-slate-300 file:mr-3 file:min-h-11 file:cursor-pointer file:rounded-xl file:border file:border-emerald-400/30 file:bg-emerald-400/10 file:px-4 file:font-semibold file:text-emerald-200" />
        {fileError
          ? <p className="mt-1 text-sm text-rose-300">{fileError}</p>
          : <p className="mt-1 text-xs text-slate-400">CSV com colunas Data, Descrição e Valor, ou OFX do seu banco. Reimportar não duplica.</p>}
      </div>

      {result && (
        <Alert tone="success" title="Extrato importado">
          {result.imported} {result.imported === 1 ? 'transação nova' : 'transações novas'}
          {result.duplicates > 0 && `, ${result.duplicates} já existiam`}
          {result.uncategorized > 0 && `, ${result.uncategorized} sem categoria (corrija na lista)`}.
          {result.balanceUpdated && ' O saldo da conta foi atualizado pelo extrato.'}
        </Alert>
      )}
      {error && (
        <Alert tone="danger" title={error.title}>
          {error.message}
        </Alert>
      )}
      <Button type="submit" block loading={upload.isPending}><FileUp className="size-4" aria-hidden /> Importar</Button>
    </form>
  );
}
