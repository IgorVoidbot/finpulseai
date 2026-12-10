import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { Calculator } from 'lucide-react';
import { type FormEvent, useState } from 'react';
import { ApiError } from '../api/client';
import { profileApi } from '../api/endpoints';
import type { Profile, Reason, TransactionCategory, UpdateProfile } from '../api/types';
import { CATEGORY_LABELS } from '../lib/labels';
import { parseMoneyInput } from '../lib/moneyInput';
import { Alert } from './ui/Alert';
import { Button } from './ui/Button';
import { MoneyField } from './ui/MoneyField';

type EstimateField = 'estimateGroceriesMonthly' | 'estimateMealsMonthly' | 'estimateTransportMonthly'
  | 'estimateHealthMonthly';

const ESTIMATE_FIELD: Partial<Record<TransactionCategory, EstimateField>> = {
  GROCERIES: 'estimateGroceriesMonthly', MEALS: 'estimateMealsMonthly',
  TRANSPORT: 'estimateTransportMonthly', HEALTH: 'estimateHealthMonthly',
};

const FIELD_LABEL: Partial<Record<TransactionCategory, string>> = {
  GROCERIES: 'Mercado', MEALS: 'Refeições fora / delivery', TRANSPORT: 'Transporte', HEALTH: 'Saúde e farmácia',
};

class IncompleteProfile extends Error {
  constructor() {
    super('Complete salário e dia do pagamento em Configurações antes de informar os gastos.');
  }
}

/**
 * PRD §12.2 (f): informa, no próprio painel, a estimativa mensal das categorias essenciais que faltam e recalcula.
 * Grava pelo PUT /profile com o salário, o dia e as estimativas já salvas: os demais campos do perfil o servidor
 * mantém. Pode informar só parte: as que continuarem faltando seguem como motivo, e o valor segue indeterminado.
 * O PUT sobrescreve as quatro estimativas, então o perfil é relido do servidor na hora de gravar: um valor velho
 * do cache (outra aba mudou a estimativa) voltaria para o banco e poderia aumentar o Saldo Livre.
 */
export function MissingEssentialsForm({ reasons }: { reasons: Reason[] }) {
  const queryClient = useQueryClient();
  const profile = useQuery({ queryKey: ['profile'], queryFn: profileApi.get });
  const categories = reasons.map((r) => r.category).filter((c): c is TransactionCategory => c !== null
    && ESTIMATE_FIELD[c] !== undefined);
  const [values, setValues] = useState<Partial<Record<TransactionCategory, string>>>({});
  const [errors, setErrors] = useState<Partial<Record<TransactionCategory, string>>>({});
  const [formError, setFormError] = useState<string | null>(null);
  const [savedMessage, setSavedMessage] = useState<string | null>(null);

  const save = useMutation({
    mutationFn: async (informed: Partial<Record<EstimateField, string>>) => {
      const current: Profile = await queryClient.fetchQuery({ queryKey: ['profile'], queryFn: profileApi.get,
        staleTime: 0 });
      if (current.netSalary === null || current.payday === null) {
        throw new IncompleteProfile();
      }
      const body: UpdateProfile = {
        netSalary: current.netSalary,
        payday: current.payday,
        estimateGroceriesMonthly: current.estimateGroceriesMonthly,
        estimateMealsMonthly: current.estimateMealsMonthly,
        estimateTransportMonthly: current.estimateTransportMonthly,
        estimateHealthMonthly: current.estimateHealthMonthly,
        ...informed,
      };
      return profileApi.update(body);
    },
    onSuccess: async (updated) => {
      queryClient.setQueryData(['profile'], updated);
      setValues({});
      setSavedMessage('Estimativa salva. Recalculando seu Saldo Livre.');
      await Promise.all([
        queryClient.invalidateQueries({ queryKey: ['safe-balance'] }),
        queryClient.invalidateQueries({ queryKey: ['plan'] }),
      ]);
    },
    // Só mensagens próprias aparecem; uma falha de rede crua (em inglês) vira o texto genérico.
    onError: (err) => setFormError(err instanceof ApiError || err instanceof IncompleteProfile ? err.message
      : 'Não foi possível salvar. Tente novamente.'),
  });

  function submit(e: FormEvent) {
    e.preventDefault();
    setFormError(null);
    setSavedMessage(null);
    const found: Partial<Record<TransactionCategory, string>> = {};
    const informed: Partial<Record<EstimateField, string>> = {};
    for (const c of categories) {
      const text = values[c]?.trim() ?? '';
      if (!text) continue;
      const parsed = parseMoneyInput(text);
      if (parsed === null) found[c] = 'Valor inválido.';
      else informed[ESTIMATE_FIELD[c] as EstimateField] = parsed;
    }
    setErrors(found);
    if (Object.keys(found).length > 0) return;
    if (Object.keys(informed).length === 0) {
      setFormError('Informe pelo menos um valor. Se não gasta nada com um item, informe 0.');
      return;
    }
    save.mutate(informed);
  }

  if (categories.length === 0) return null;
  return (
    <form onSubmit={submit} noValidate className="mt-5 space-y-3 rounded-xl border border-emerald-400/20
      bg-emerald-400/[0.04] p-4" aria-labelledby="missing-essentials-title">
      <p id="missing-essentials-title" className="text-sm font-semibold text-slate-100">
        Quanto você gasta por mês com {categories.length === 1 ? 'isto' : 'estes itens'}?
      </p>
      <p className="text-xs leading-relaxed text-slate-400">
        Um valor aproximado basta. Se não gasta nada com algum item, informe 0. Depois, o histórico dos seus extratos
        ajusta a conta.
      </p>
      {formError && <Alert tone="danger">{formError}</Alert>}
      {/* Anuncia o envio parcial a leitores de tela: o campo salvo some e o foco sairia sem aviso. */}
      <p role="status" aria-live="polite" className={savedMessage ? 'text-xs text-emerald-200' : 'sr-only'}>
        {savedMessage}
      </p>
      <div className="grid gap-3 sm:grid-cols-2">
        {categories.map((c) => (
          <MoneyField key={c} label={FIELD_LABEL[c] ?? CATEGORY_LABELS[c]} value={values[c] ?? ''}
            error={errors[c]} onChange={(text) => setValues((v) => ({ ...v, [c]: text }))} />
        ))}
      </div>
      <Button type="submit" block loading={save.isPending} disabled={!profile.isSuccess}>
        <Calculator className="size-4" aria-hidden /> Calcular meu Saldo Livre
      </Button>
    </form>
  );
}
