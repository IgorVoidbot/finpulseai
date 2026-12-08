import { screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { Route, Routes } from 'react-router';
import { saveSession } from '../api/session';
import type { Account, Profile } from '../api/types';
import { renderWithProviders, stubApi } from '../test/render';
import { SettingsPage } from './SettingsPage';

afterEach(() => vi.unstubAllGlobals());

const profile: Profile = {
  netSalary: '4500.00', payday: 5, estimateGroceriesMonthly: '900.00', estimateMealsMonthly: null,
  estimateTransportMonthly: null, estimateHealthMonthly: null, reserveMonths: 3, safetyFloor: '200.00',
  safetyPercent: '0.10000000', minContribution: '50.00', targetFixedIncome: '0.60000000', targetEquity: '0.30000000',
  targetReits: '0.10000000', onboardingComplete: true,
};

function setup() {
  saveSession('token-valido', 3600);
  return renderWithProviders(
    <Routes>
      <Route path="/configuracoes" element={<SettingsPage />} />
      <Route path="/entrar" element={<p>Tela de login</p>} />
    </Routes>,
    { route: '/configuracoes' },
  );
}

const baseRoutes = { 'GET /api/v1/profile': { body: profile }, 'GET /api/v1/accounts': { body: [] } };

describe('SettingsPage — exclusão de conta (LGPD)', () => {
  it('só libera a exclusão depois de digitar EXCLUIR; após o 204 limpa a sessão e vai para o login', async () => {
    let deleteCalls = 0;
    stubApi({ ...baseRoutes, 'DELETE /api/v1/me': () => { deleteCalls++; return { status: 204 }; } });
    setup();
    await userEvent.click(await screen.findByRole('button', { name: 'Excluir minha conta' }));
    const dialog = screen.getByRole('dialog', { name: 'Excluir minha conta' });
    const confirm = within(dialog).getByRole('button', { name: 'Excluir definitivamente' });
    expect(confirm).toBeDisabled();

    await userEvent.type(within(dialog).getByLabelText('Digite EXCLUIR para confirmar'), 'excluir');
    expect(confirm).toBeDisabled();
    await userEvent.clear(within(dialog).getByLabelText('Digite EXCLUIR para confirmar'));
    await userEvent.type(within(dialog).getByLabelText('Digite EXCLUIR para confirmar'), 'EXCLUIR');
    expect(confirm).toBeEnabled();
    expect(sessionStorage.getItem('finpulse.token')).toBe('token-valido');

    await userEvent.click(confirm);
    expect(await screen.findByText('Tela de login')).toBeInTheDocument();
    expect(deleteCalls).toBe(1);
    expect(sessionStorage.getItem('finpulse.token')).toBeNull();
  });

  it('mantém a sessão e mostra o erro se a exclusão falhar', async () => {
    stubApi({ ...baseRoutes, 'DELETE /api/v1/me': { status: 503, body: { detail: 'Tente novamente em instantes.' } } });
    setup();
    await userEvent.click(await screen.findByRole('button', { name: 'Excluir minha conta' }));
    const dialog = screen.getByRole('dialog', { name: 'Excluir minha conta' });
    await userEvent.type(within(dialog).getByLabelText('Digite EXCLUIR para confirmar'), 'EXCLUIR');
    await userEvent.click(within(dialog).getByRole('button', { name: 'Excluir definitivamente' }));
    expect(await within(dialog).findByRole('alert')).toHaveTextContent('Tente novamente em instantes.');
    expect(sessionStorage.getItem('finpulse.token')).toBe('token-valido');
  });
});

describe('SettingsPage — perfil', () => {
  it('orienta quem recebe vale também em Configurações', async () => {
    stubApi(baseRoutes);
    setup();
    expect(await screen.findByLabelText('Dia do pagamento')).toHaveAccessibleDescription(/vale.*pagamento principal/i);
    expect(screen.getByLabelText('Salário líquido mensal')).toHaveAccessibleDescription(/some o vale/i);
  });

  it('envia o perfil completo, com alocação em frações e campos não editados preservados', async () => {
    let put: unknown = null;
    stubApi({ ...baseRoutes, 'PUT /api/v1/profile': (init) => { put = JSON.parse(init.body as string); return { body: profile }; } });
    setup();
    const meals = await screen.findByLabelText('Refeições fora / delivery');
    expect(screen.getByLabelText('Salário líquido mensal')).toHaveValue('4.500,00');
    await userEvent.type(meals, '350');
    await userEvent.clear(screen.getByLabelText('Ações %'));
    await userEvent.type(screen.getByLabelText('Ações %'), '35');
    await userEvent.click(screen.getByRole('button', { name: 'Salvar perfil' }));
    expect(screen.getByText('Os três percentuais devem somar 100%.')).toBeInTheDocument();

    await userEvent.clear(screen.getByLabelText('FIIs %'));
    await userEvent.type(screen.getByLabelText('FIIs %'), '5');
    await userEvent.click(screen.getByRole('button', { name: 'Salvar perfil' }));
    expect(await screen.findByText(/Perfil salvo/)).toBeInTheDocument();
    expect(put).toEqual({
      netSalary: '4500.00', payday: 5, estimateGroceriesMonthly: '900.00', estimateMealsMonthly: '350.00',
      estimateTransportMonthly: null, estimateHealthMonthly: null, reserveMonths: 3, safetyFloor: '200.00',
      safetyPercent: '0.10000000', minContribution: '50.00', targetFixedIncome: '0.60', targetEquity: '0.35', targetReits: '0.05',
    });
  });
});

describe('SettingsPage — editar conta (S7-12, R-33)', () => {
  const checking: Account = { id: 'acc-1', name: 'Conta corrente', type: 'CHECKING', balance: '3280.00',
    balanceUpdatedAt: '2026-12-06T12:00:00Z', closingDay: null, dueDay: null, version: 4 };

  async function openEdit() {
    setup();
    await userEvent.click(await screen.findByRole('button', { name: 'Editar Conta corrente' }));
    return screen.getByRole('dialog', { name: 'Editar conta' });
  }

  it('renomear envia só metadados, sem saldo, e não confirma o saldo', async () => {
    const calls: { key: string; body: unknown }[] = [];
    stubApi({ ...baseRoutes, 'GET /api/v1/accounts': { body: [checking] },
      'PUT /api/v1/accounts/acc-1': (init) => {
        calls.push({ key: 'metadata', body: JSON.parse(init.body as string) });
        return { body: { ...checking, name: 'Conta Principal', version: 5 } };
      },
      'PUT /api/v1/accounts/acc-1/balance': () => { calls.push({ key: 'balance', body: null }); return { body: checking }; },
    });
    const dialog = await openEdit();
    await userEvent.clear(within(dialog).getByLabelText('Nome'));
    await userEvent.type(within(dialog).getByLabelText('Nome'), 'Conta Principal');
    await userEvent.click(within(dialog).getByRole('button', { name: 'Salvar' }));
    expect(await screen.findByText('Conta atualizada.')).toBeInTheDocument();
    expect(calls).toEqual([{ key: 'metadata', body: { name: 'Conta Principal' } }]);
  });

  it('cartão: renomear não reenvia o ciclo, e mudar o vencimento envia só o vencimento', async () => {
    // Achado 3 da revisão do Codex (R-33, RF-I9): reenviar dueDay=12 desfazia um vencimento mudado para 5 em outra aba.
    const card: Account = { id: 'card-1', name: 'Cartão', type: 'CREDIT_CARD', balance: '0.00',
      balanceUpdatedAt: '2026-12-06T12:00:00Z', closingDay: 3, dueDay: 12, version: 2 };
    const bodies: unknown[] = [];
    stubApi({ ...baseRoutes, 'GET /api/v1/accounts': { body: [card] },
      'PUT /api/v1/accounts/card-1': (init) => {
        bodies.push(JSON.parse(init.body as string));
        return { body: { ...card, version: card.version + 1 } };
      },
    });
    setup();
    await userEvent.click(await screen.findByRole('button', { name: 'Editar Cartão' }));
    let dialog = screen.getByRole('dialog', { name: 'Editar conta' });
    await userEvent.clear(within(dialog).getByLabelText('Nome'));
    await userEvent.type(within(dialog).getByLabelText('Nome'), 'Cartão Roxo');
    await userEvent.click(within(dialog).getByRole('button', { name: 'Salvar' }));
    expect(await screen.findByText('Conta atualizada.')).toBeInTheDocument();

    await userEvent.click(await screen.findByRole('button', { name: 'Editar Cartão' }));
    dialog = screen.getByRole('dialog', { name: 'Editar conta' });
    await userEvent.clear(within(dialog).getByLabelText('Dia do vencimento'));
    await userEvent.type(within(dialog).getByLabelText('Dia do vencimento'), '5');
    await userEvent.click(within(dialog).getByRole('button', { name: 'Salvar' }));
    await vi.waitFor(() => expect(bodies).toHaveLength(2));
    expect(bodies).toEqual([{ name: 'Cartão Roxo' }, { dueDay: 5 }]);
  });

  it('cartão: depois de um 409, a nova tentativa não reenvia o vencimento que outra aba mudou', async () => {
    // Revisão do achado 3: o 409 relia a conta e trocava o ciclo na base de comparação, mas o campo seguia com 12. A
    // nova tentativa via uma "mudança" que a pessoa não fez e enviava dueDay=12, desfazendo o 5 da outra aba.
    let current: Account = { id: 'card-1', name: 'Cartão', type: 'CREDIT_CARD', balance: '0.00',
      balanceUpdatedAt: '2026-12-06T12:00:00Z', closingDay: 3, dueDay: 12, version: 2 };
    const opened = current;
    const metadata: unknown[] = [];
    const confirms: unknown[] = [];
    stubApi({ ...baseRoutes, 'GET /api/v1/accounts': () => ({ body: [current] }),
      'PUT /api/v1/accounts/card-1/balance': (init) => {
        const body = JSON.parse(init.body as string) as { balance: string; expectedVersion: number };
        confirms.push(body);
        if (body.expectedVersion !== current.version) {
          return { status: 409, body: { detail: 'Esta conta foi alterada desde que você abriu a tela.' } };
        }
        current = { ...current, balance: body.balance, version: current.version + 1 };
        return { body: current };
      },
      'PUT /api/v1/accounts/card-1': (init) => {
        metadata.push(JSON.parse(init.body as string));
        return { body: current };
      },
    });
    setup();
    await userEvent.click(await screen.findByRole('button', { name: 'Editar Cartão' }));
    const dialog = screen.getByRole('dialog', { name: 'Editar conta' });
    current = { ...opened, dueDay: 5, version: 3 }; // outra aba mudou o vencimento
    await userEvent.clear(within(dialog).getByLabelText('Saldo da fatura'));
    await userEvent.type(within(dialog).getByLabelText('Saldo da fatura'), '450');
    await userEvent.click(within(dialog).getByRole('button', { name: 'Salvar' }));
    expect(await within(dialog).findByRole('alert')).toHaveTextContent('alterada');
    await userEvent.click(within(dialog).getByRole('button', { name: 'Salvar' }));
    expect(await screen.findByText('Conta atualizada.')).toBeInTheDocument();
    expect(confirms).toEqual([{ balance: '450.00', expectedVersion: 2 }, { balance: '450.00', expectedVersion: 3 }]);
    expect(metadata).toEqual([]);
    expect(current.dueDay).toBe(5);
  });

  it('409: mostra o motivo e o saldo registrado, mantém o valor digitado e a nova tentativa usa a versão relida', async () => {
    let current = checking;
    const sent: unknown[] = [];
    stubApi({ ...baseRoutes, 'GET /api/v1/accounts': () => ({ body: [current] }),
      'PUT /api/v1/accounts/acc-1/balance': (init) => {
        const body = JSON.parse(init.body as string) as { balance: string; expectedVersion: number };
        sent.push(body);
        if (body.expectedVersion !== current.version) {
          return { status: 409, body: { detail: 'Esta conta foi alterada desde que você abriu a tela. Confira o saldo atual e confirme de novo.' } };
        }
        current = { ...current, balance: body.balance, version: current.version + 1 };
        return { body: current };
      },
    });
    const dialog = await openEdit();
    current = { ...checking, balance: '3080.00', version: 5 }; // outra aba lançou um gasto
    const field = within(dialog).getByLabelText('Saldo atual');
    await userEvent.clear(field);
    await userEvent.type(field, '3000');
    await userEvent.click(within(dialog).getByRole('button', { name: 'Salvar' }));
    expect(await within(dialog).findByRole('alert')).toHaveTextContent('foi alterada desde que você abriu');
    expect(sent).toEqual([{ balance: '3000.00', expectedVersion: 4 }]);
    expect(await within(dialog).findByText(/Saldo registrado agora: R\$ 3\.080,00/)).toBeInTheDocument();
    expect(within(dialog).getByLabelText('Saldo atual')).toHaveValue('3000');

    // Salvar de novo sem redigitar confirma o valor declarado com a versão relida (nunca "sucesso" sem gravar).
    await userEvent.click(within(dialog).getByRole('button', { name: 'Salvar' }));
    expect(await screen.findByText('Conta atualizada.')).toBeInTheDocument();
    expect(sent[1]).toEqual({ balance: '3000.00', expectedVersion: 5 });
  });

  it('"Confirmar este saldo" confirma o mesmo valor com a versão lida', async () => {
    let sent: unknown = null;
    stubApi({ ...baseRoutes, 'GET /api/v1/accounts': { body: [checking] },
      'PUT /api/v1/accounts/acc-1/balance': (init) => {
        sent = JSON.parse(init.body as string);
        return { body: { ...checking, version: 5 } };
      },
    });
    const dialog = await openEdit();
    await userEvent.click(within(dialog).getByRole('button', { name: 'Confirmar este saldo' }));
    expect(await screen.findByText('Saldo confirmado.')).toBeInTheDocument();
    expect(sent).toEqual({ balance: '3280.00', expectedVersion: 4 });
  });

  it('salvar sem mudar nada não chama a API nem diz que atualizou', async () => {
    const fetchFn = stubApi({ ...baseRoutes, 'GET /api/v1/accounts': { body: [checking] } });
    const dialog = await openEdit();
    await userEvent.click(within(dialog).getByRole('button', { name: 'Salvar' }));
    expect(await screen.findByText('Nada foi alterado.')).toBeInTheDocument();
    expect(fetchFn.mock.calls.filter(([, i]) => (i as RequestInit | undefined)?.method === 'PUT')).toHaveLength(0);
  });

  it('saldo confirmado e metadados com falha: recarrega a lista e a nova tentativa reenvia só os metadados', async () => {
    const calls: string[] = [];
    let metadataFails = true;
    let current = checking;
    stubApi({ ...baseRoutes, 'GET /api/v1/accounts': () => ({ body: [current] }),
      'PUT /api/v1/accounts/acc-1/balance': () => {
        calls.push('balance');
        current = { ...checking, balance: '3000.00', version: 5 };
        return { body: current };
      },
      'PUT /api/v1/accounts/acc-1': () => {
        calls.push('metadata');
        if (metadataFails) { metadataFails = false; return { status: 503, body: { detail: 'Falha temporária.' } }; }
        return { body: { ...checking, name: 'Principal', balance: '3000.00', version: 6 } };
      },
    });
    const dialog = await openEdit();
    await userEvent.clear(within(dialog).getByLabelText('Nome'));
    await userEvent.type(within(dialog).getByLabelText('Nome'), 'Principal');
    await userEvent.clear(within(dialog).getByLabelText('Saldo atual'));
    await userEvent.type(within(dialog).getByLabelText('Saldo atual'), '3000');
    await userEvent.click(within(dialog).getByRole('button', { name: 'Salvar' }));
    expect(await within(dialog).findByRole('alert')).toHaveTextContent('Falha temporária.');
    expect(await screen.findByText('R$ 3.000,00')).toBeInTheDocument(); // a lista já mostra o saldo confirmado
    await userEvent.click(within(dialog).getByRole('button', { name: 'Salvar' }));
    expect(await screen.findByText('Conta atualizada.')).toBeInTheDocument();
    expect(calls).toEqual(['balance', 'metadata', 'metadata']);
  });

  it('saldo com 17 dígitos: 1 centavo de diferença é detectado (sem float)', async () => {
    const big: Account = { ...checking, balance: '99999999999999999.99' };
    let sent: unknown = null;
    stubApi({ ...baseRoutes, 'GET /api/v1/accounts': { body: [big] },
      'PUT /api/v1/accounts/acc-1/balance': (init) => { sent = JSON.parse(init.body as string); return { body: big }; },
    });
    const dialog = await openEdit();
    await userEvent.clear(within(dialog).getByLabelText('Saldo atual'));
    await userEvent.type(within(dialog).getByLabelText('Saldo atual'), '99999999999999999,98');
    await userEvent.click(within(dialog).getByRole('button', { name: 'Salvar' }));
    expect(await screen.findByText('Conta atualizada.')).toBeInTheDocument();
    expect(sent).toEqual({ balance: '99999999999999999.98', expectedVersion: 4 });
  });
});

describe('SettingsPage — data de confirmação do saldo no fuso de Brasília', () => {
  const at = (balanceUpdatedAt: string): Account => ({ id: 'acc-1', name: 'Conta corrente', type: 'CHECKING',
    balance: '3280.00', balanceUpdatedAt, closingDay: null, dueDay: null, version: 4 });

  it('confirmação às 22h30 de 06/12 em Brasília (01h30 UTC de 07/12) mostra 06/12, não o dia seguinte', async () => {
    stubApi({ ...baseRoutes, 'GET /api/v1/accounts': { body: [at('2026-12-07T01:30:00Z')] } });
    setup();
    expect(await screen.findByText(/Atualizado em 06 de dez/)).toBeInTheDocument();
    expect(screen.queryByText(/Atualizado em 07 de dez/)).not.toBeInTheDocument();
  });

  it('confirmação às 00h30 de 07/12 em Brasília (03h30 UTC) mostra 07/12', async () => {
    stubApi({ ...baseRoutes, 'GET /api/v1/accounts': { body: [at('2026-12-07T03:30:00Z')] } });
    setup();
    expect(await screen.findByText(/Atualizado em 07 de dez/)).toBeInTheDocument();
  });
});
