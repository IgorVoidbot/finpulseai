import { act, fireEvent, screen } from '@testing-library/react';
import { projection } from '../test/fixtures';
import { renderWithProviders, stubApi } from '../test/render';
import { CompoundSimulatorChart, DEBOUNCE_MS } from './CompoundSimulatorChart';

afterEach(() => {
  vi.useRealTimers();
  vi.unstubAllGlobals();
});

function scaled(invested12: string) {
  const p = projection();
  return { ...p, horizons: p.horizons.map((h, i) => (i === 0 ? { ...h, invested: invested12 } : h)) };
}

describe('CompoundSimulatorChart', () => {
  it('usa a projeção do plano sem nova requisição e mostra o cenário de queda em reais', () => {
    const fetchFn = stubApi({});
    renderWithProviders(<CompoundSimulatorChart initialMonthly="300.00" initialProjection={projection()} />);
    expect(screen.getByLabelText(/Se você aportar/)).toHaveValue('300');
    expect(screen.getByText('R$ 300,00')).toBeInTheDocument();
    // Pessimista (60 meses) 5.400 < 6.000 investidos → destaque de perda de poder de compra.
    expect(screen.getByTestId('equity-60')).toHaveTextContent('Pessimista R$ 5.400,00');
    expect(screen.getByTestId('equity-60')).toHaveTextContent('perde poder de compra');
    expect(screen.getByTestId('equity-12')).toHaveTextContent('Base R$ 1.252,40');
    expect(fetchFn).not.toHaveBeenCalled();
  });

  it('faz uma única requisição após o debounce e mantém o resultado anterior enquanto carrega', async () => {
    vi.useFakeTimers({ shouldAdvanceTime: true });
    const fetchFn = stubApi({ 'GET /api/v1/plan/simulation': { body: scaled('9999.00') } });
    renderWithProviders(<CompoundSimulatorChart initialMonthly="300.00" initialProjection={projection()} />);
    const slider = screen.getByLabelText(/Se você aportar/);

    fireEvent.change(slider, { target: { value: '400' } });
    fireEvent.change(slider, { target: { value: '450' } });
    fireEvent.change(slider, { target: { value: '500' } });
    expect(screen.getByText('R$ 500,00')).toBeInTheDocument();
    // Antes do debounce: nenhum pedido, e a tabela anterior continua na tela (sem "piscar").
    expect(fetchFn).not.toHaveBeenCalled();
    expect(screen.getByText('R$ 1.275,77')).toBeInTheDocument();

    await act(async () => { await vi.advanceTimersByTimeAsync(DEBOUNCE_MS + 10); });

    expect(fetchFn).toHaveBeenCalledOnce();
    expect(fetchFn.mock.calls[0]?.[0]).toBe('/api/v1/plan/simulation?monthlyContribution=500.00');
    expect(await screen.findByText('R$ 9.999,00', { selector: 'td' })).toBeInTheDocument();
  });

  it('mostra erro com nova tentativa quando não há dados', async () => {
    stubApi({ 'GET /api/v1/plan/simulation': { status: 503, body: { detail: 'Dados de mercado indisponíveis agora.' } } });
    renderWithProviders(<CompoundSimulatorChart initialMonthly="300.00" initialProjection={null} />);
    expect(await screen.findByText('Dados de mercado indisponíveis agora.')).toBeInTheDocument();
  });
});
