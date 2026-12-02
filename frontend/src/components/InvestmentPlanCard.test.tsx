import { screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { plan } from '../test/fixtures';
import { renderWithProviders, stubApi } from '../test/render';
import { InvestmentPlanCard } from './InvestmentPlanCard';

afterEach(() => vi.unstubAllGlobals());

describe('InvestmentPlanCard', () => {
  it('mostra itens por classe, cotas, sobra acumulando, regras e aviso educacional', () => {
    stubApi({});
    renderWithProviders(<InvestmentPlanCard data={plan()} />);
    const items = within(screen.getByRole('list', { name: 'Itens do plano' })).getAllByRole('listitem');
    expect(items).toHaveLength(3);
    expect(items[0]).toHaveTextContent('Reserva de emergência');
    expect(items[0]).toHaveTextContent('R$ 100,00');
    expect(items[2]).toHaveTextContent('1 cota × R$ 35,00');
    expect(items[2]).toHaveTextContent('(ITUB4, exemplo)');
    expect(items[2]).toHaveTextContent('preço desatualizado');
    expect(screen.getByText(/R\$ 45,00 ficam em liquidez diária \(TESOURO-SELIC\), juntando para KNRI11/)).toBeInTheDocument();
    expect(screen.getByText('Reserva de emergência primeiro')).toBeInTheDocument();
    expect(screen.getByRole('progressbar', { name: 'Reserva de emergência' }))
      .toHaveAttribute('aria-valuetext', 'R$ 2.600,00 de R$ 2.700,00');
    expect(screen.getByText(/Cotações desatualizadas/)).toBeInTheDocument();
    expect(screen.getByTestId('disclaimer')).toHaveTextContent('Não é recomendação de investimento');
  });

  it('renderiza os 3 blocos da explicação na ordem, com o primeiro aberto', () => {
    stubApi({});
    renderWithProviders(<InvestmentPlanCard data={plan()} />);
    const section = screen.getByRole('region', { name: 'Entenda o plano' });
    const summaries = within(section).getAllByText(/\?$|Riscos e liquidez/, { selector: 'summary' });
    expect(summaries.map((s) => s.textContent)).toEqual([
      'Por que este plano?', 'O que cada item faz na prática?', 'Riscos e liquidez',
    ]);
    expect(screen.getByTestId('explanation-WHY')).toHaveAttribute('open');
    expect(screen.getByTestId('explanation-ITEMS')).not.toHaveAttribute('open');
    expect(screen.getByTestId('explanation-RISKS')).not.toHaveAttribute('open');
    expect(screen.getByTestId('explanation-WHY')).toHaveTextContent('completa a sua reserva de emergência');
    expect(screen.getByTestId('explanation-WHY')).toHaveTextContent('no máximo 3 ativos');
    expect(screen.getByTestId('explanation-RISKS')).toHaveTextContent('pode valer menos do que você investiu');
  });

  it('abre um bloco fechado ao clicar no título', async () => {
    stubApi({});
    renderWithProviders(<InvestmentPlanCard data={plan()} />);
    await userEvent.click(screen.getByText('Riscos e liquidez', { selector: 'summary' }));
    expect(screen.getByTestId('explanation-RISKS')).toHaveAttribute('open');
  });

  it('não renderiza a seção quando não há explicação', () => {
    stubApi({});
    renderWithProviders(<InvestmentPlanCard data={plan({ explanation: null })} />);
    expect(screen.queryByRole('region', { name: 'Entenda o plano' })).not.toBeInTheDocument();
    expect(screen.getByTestId('disclaimer')).toBeInTheDocument();
  });

  it('sinaliza degradação quando o BCB está fora (sem indicadores)', () => {
    stubApi({});
    renderWithProviders(<InvestmentPlanCard data={plan({ projection: null, market: { indicators: null,
      staleQuotes: [], unavailableQuotes: [], warning: 'Simulação indisponível: não foi possível obter Selic/CDI agora.' } })} />);
    expect(screen.getByText('Dados de mercado limitados')).toBeInTheDocument();
    expect(screen.getByText(/Simulação indisponível/)).toBeInTheDocument();
  });

  it('R0: explica que não há aporte hoje e esconde o botão', () => {
    stubApi({});
    const base = plan();
    renderWithProviders(<InvestmentPlanCard data={plan({ plan: { ...base.plan, amount: '5.00', rules: ['R0_BELOW_MINIMUM'],
      items: [], leftover: '5.00', accumulatingFor: [] } })} />);
    expect(screen.getByRole('region', { name: 'Entenda o plano' })).toBeInTheDocument();
    expect(screen.queryByText(/abaixo do mínimo para aportar/)).not.toBeInTheDocument();
    expect(screen.queryByRole('button', { name: /já investi/i })).not.toBeInTheDocument();
  });

  it('R0 sem explicação: o card mostra a frase própria', () => {
    stubApi({});
    const base = plan();
    renderWithProviders(<InvestmentPlanCard data={plan({ explanation: null, plan: { ...base.plan, amount: '5.00',
      rules: ['R0_BELOW_MINIMUM'], items: [], leftover: '5.00', accumulatingFor: [] } })} />);
    expect(screen.getByText(/abaixo do mínimo para aportar/)).toBeInTheDocument();
  });

  it('confirma o aporte com cotas para renda variável e valor para renda fixa', async () => {
    let posted: unknown = null;
    stubApi({ 'POST /api/v1/contributions': (init) => {
      posted = JSON.parse(init.body as string);
      return { status: 201, body: { id: 'c1', totalAmount: '255.00' } };
    } });
    renderWithProviders(<InvestmentPlanCard data={plan()} />);
    await userEvent.click(screen.getByRole('button', { name: 'Já investi esse valor' }));
    expect(screen.getByText(/Vamos debitar o valor da sua conta corrente/)).toBeInTheDocument();
    await userEvent.click(screen.getByRole('button', { name: /confirmar/i }));
    expect(await screen.findByText(/Aporte registrado/)).toBeInTheDocument();
    expect(posted).toEqual({ items: [
      { ticker: 'TESOURO-SELIC', amount: '100.00' },
      { ticker: 'TESOURO-IPCA', amount: '120.00' },
      { ticker: 'ITUB4', quantity: '1', unitPrice: '35.00' },
    ] });
  });

  it('mostra o erro do backend na confirmação', async () => {
    stubApi({ 'POST /api/v1/contributions': { status: 422, body: { detail: 'Ativo fora do catálogo: XPTO' } } });
    renderWithProviders(<InvestmentPlanCard data={plan()} />);
    await userEvent.click(screen.getByRole('button', { name: 'Já investi esse valor' }));
    await userEvent.click(screen.getByRole('button', { name: /confirmar/i }));
    expect(await screen.findByRole('alert')).toHaveTextContent('Ativo fora do catálogo: XPTO');
  });
});
