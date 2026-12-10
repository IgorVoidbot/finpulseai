import { screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { Route, Routes } from 'react-router';
import { renderWithProviders, stubApi } from '../test/render';
import { OnboardingPage } from './OnboardingPage';

afterEach(() => vi.unstubAllGlobals());

const profileResponse = { onboardingComplete: true };

function setup() {
  return renderWithProviders(
    <Routes>
      <Route path="/boas-vindas" element={<OnboardingPage />} />
      <Route path="/" element={<p>Painel</p>} />
    </Routes>,
    { route: '/boas-vindas' },
  );
}

// Seletor alterado em 10/12/2026 (relatório do novato): estes fluxos deixam estimativas em branco, então o botão
// final se chama "Preencher depois" (antes, sempre "Ver meu Saldo Livre"). O que os testes conferem não mudou.
describe('OnboardingPage', () => {
  it('orienta quem recebe vale: dia do pagamento principal e salário somando vale e restante', () => {
    stubApi({});
    setup();
    expect(screen.getByLabelText('Dia do pagamento')).toHaveAccessibleDescription(/vale.*pagamento principal/i);
    expect(screen.getByLabelText('Salário líquido mensal')).toHaveAccessibleDescription(/some o vale/i);
  });

  it('valida cada passo antes de avançar', async () => {
    stubApi({});
    setup();
    await userEvent.click(screen.getByRole('button', { name: /continuar/i }));
    expect(screen.getByText('Informe seu salário líquido (ex.: 3.500,00).')).toBeInTheDocument();
    expect(screen.getByText('Informe um dia entre 1 e 31.')).toBeInTheDocument();

    await userEvent.type(screen.getByLabelText('Salário líquido mensal'), '4.500,00');
    await userEvent.type(screen.getByLabelText('Dia do pagamento'), '32');
    await userEvent.click(screen.getByRole('button', { name: /continuar/i }));
    expect(screen.getByText('Informe um dia entre 1 e 31.')).toBeInTheDocument();
    expect(screen.queryByText(/salário líquido \(ex/)).not.toBeInTheDocument();
  });

  it('completa os 3 passos, grava perfil e contas com valores canônicos e abre o painel', async () => {
    const calls: { key: string; body: unknown }[] = [];
    const record = (key: string, response: unknown) => (init: RequestInit) => {
      calls.push({ key, body: init.body ? JSON.parse(init.body as string) : null });
      return { status: key.startsWith('POST') ? 201 : 200, body: response };
    };
    stubApi({
      'GET /api/v1/accounts': { body: [] },
      'PUT /api/v1/profile': record('PUT profile', profileResponse),
      'POST /api/v1/accounts': record('POST accounts', { id: 'x' }),
    });
    setup();

    await userEvent.type(screen.getByLabelText('Salário líquido mensal'), '4.500,00');
    await userEvent.type(screen.getByLabelText('Dia do pagamento'), '5');
    await userEvent.click(screen.getByRole('button', { name: /continuar/i }));

    await userEvent.type(screen.getByLabelText('Saldo atual da conta corrente'), '-120,50');
    await userEvent.type(screen.getByLabelText(/Reserva de emergência/), '1.000');
    await userEvent.click(screen.getByLabelText('Tenho cartão de crédito'));
    await userEvent.type(screen.getByLabelText('Dia do fechamento'), '3');
    await userEvent.type(screen.getByLabelText('Dia do vencimento'), '10');
    await userEvent.click(screen.getByRole('button', { name: /continuar/i }));

    await userEvent.type(screen.getByLabelText('Mercado'), '900');
    await userEvent.type(screen.getByLabelText('Transporte'), '250,5');
    await userEvent.click(screen.getByRole('button', { name: /preencher depois/i }));

    expect(await screen.findByText('Painel')).toBeInTheDocument();
    expect(calls[0]).toEqual({ key: 'PUT profile', body: {
      netSalary: '4500.00', payday: 5, estimateGroceriesMonthly: '900.00', estimateMealsMonthly: null,
      estimateTransportMonthly: '250.50', estimateHealthMonthly: null } });
    expect(calls.slice(1).map((c) => c.body)).toEqual([
      { name: 'Conta corrente', type: 'CHECKING', balance: '-120.50' },
      { name: 'Reserva de emergência', type: 'RESERVE', balance: '1000.00' },
      { name: 'Cartão de crédito', type: 'CREDIT_CARD', closingDay: 3, dueDay: 10 },
    ]);
  });

  // Relatório do novato (10/12/2026): o passo dizia que dá para pular, mas o único botão prometia o Saldo Livre.
  // Vazio = não informado (o Saldo Livre fica indeterminado); 0 digitado = não gasta com isso.
  it('último passo: "Preencher depois" enquanto faltar estimativa, "Ver meu Saldo Livre" com as quatro', async () => {
    stubApi({ 'GET /api/v1/accounts': { body: [] } });
    setup();
    await userEvent.type(screen.getByLabelText('Salário líquido mensal'), '4.500,00');
    await userEvent.type(screen.getByLabelText('Dia do pagamento'), '5');
    await userEvent.click(screen.getByRole('button', { name: /continuar/i }));
    await userEvent.type(screen.getByLabelText('Saldo atual da conta corrente'), '2000');
    await userEvent.click(screen.getByRole('button', { name: /continuar/i }));

    expect(screen.getByRole('button', { name: /preencher depois/i })).toBeInTheDocument();
    expect(screen.queryByRole('button', { name: /ver meu saldo livre/i })).not.toBeInTheDocument();

    await userEvent.type(screen.getByLabelText('Mercado'), '900');
    await userEvent.type(screen.getByLabelText(/Refeições/), '0');
    await userEvent.type(screen.getByLabelText('Transporte'), '250');
    expect(screen.getByRole('button', { name: /preencher depois/i })).toBeInTheDocument();

    await userEvent.type(screen.getByLabelText(/Saúde/), '0');
    expect(screen.getByRole('button', { name: /ver meu saldo livre/i })).toBeInTheDocument();
    expect(screen.queryByRole('button', { name: /preencher depois/i })).not.toBeInTheDocument();

    // Espaço em branco não conta como valor informado.
    await userEvent.clear(screen.getByLabelText(/Saúde/));
    await userEvent.type(screen.getByLabelText(/Saúde/), '   ');
    expect(screen.getByRole('button', { name: /preencher depois/i })).toBeInTheDocument();
  });

  it('com os quatro campos preenchidos com valor inválido, o rótulo é "Ver meu Saldo Livre", mas nada é gravado', async () => {
    const puts: unknown[] = [];
    stubApi({ 'GET /api/v1/accounts': { body: [] },
      'PUT /api/v1/profile': (init) => { puts.push(init.body); return { body: profileResponse }; } });
    setup();
    await userEvent.type(screen.getByLabelText('Salário líquido mensal'), '4.500,00');
    await userEvent.type(screen.getByLabelText('Dia do pagamento'), '5');
    await userEvent.click(screen.getByRole('button', { name: /continuar/i }));
    await userEvent.type(screen.getByLabelText('Saldo atual da conta corrente'), '2000');
    await userEvent.click(screen.getByRole('button', { name: /continuar/i }));
    for (const label of ['Mercado', /Refeições/, 'Transporte', /Saúde/]) {
      await userEvent.type(screen.getByLabelText(label), 'abc');
    }
    await userEvent.click(screen.getByRole('button', { name: /ver meu saldo livre/i }));
    expect(screen.getAllByText('Valor inválido.')).toHaveLength(4);
    expect(puts).toHaveLength(0);
  });

  it('mostra o erro do backend e permite tentar de novo', async () => {
    stubApi({
      'GET /api/v1/accounts': { body: [] },
      'PUT /api/v1/profile': { status: 503, body: { detail: 'Serviço temporariamente indisponível.' } },
    });
    setup();
    await userEvent.type(screen.getByLabelText('Salário líquido mensal'), '3000');
    await userEvent.type(screen.getByLabelText('Dia do pagamento'), '5');
    await userEvent.click(screen.getByRole('button', { name: /continuar/i }));
    await userEvent.type(screen.getByLabelText('Saldo atual da conta corrente'), '0');
    await userEvent.click(screen.getByRole('button', { name: /continuar/i }));
    await userEvent.click(screen.getByRole('button', { name: /preencher depois/i }));
    expect(await screen.findByRole('alert')).toHaveTextContent('Serviço temporariamente indisponível.');
    expect(screen.getByRole('button', { name: /preencher depois/i })).toBeEnabled();
  });
});
