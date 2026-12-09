import type { Transaction } from '../api/types';
import { summarize } from './transactions';

const tx = (amount: string, category: Transaction['category'], accountId = 'acc-1'): Transaction => ({
  id: `${accountId}-${amount}-${category}`, accountId, occurredOn: '2026-12-05', amount, description: 'x', category,
  categorySource: 'NONE', source: 'CSV',
});

describe('summarize', () => {
  const mixed = [
    tx('4500.00', 'INCOME'),
    tx('-1000.00', 'SHOPPING', 'card'),
    tx('-1000.00', 'CREDIT_CARD_PAYMENT'),
    tx('1000.00', 'CREDIT_CARD_PAYMENT', 'card'),
  ];

  it('com cartão, pagamento de fatura não conta como entrada nem como saída (a compra no cartão já é a saída)', () => {
    expect(summarize(mixed, true)).toEqual({ count: 4, inflows: '4500.00', outflows: '1000.00', billPayments: 2 });
  });

  it('sem cartão cadastrado, o pagamento de fatura é o único registro do gasto e continua como saída', () => {
    expect(summarize([tx('4500.00', 'INCOME'), tx('-1500.00', 'CREDIT_CARD_PAYMENT')], false))
      .toEqual({ count: 2, inflows: '4500.00', outflows: '1500.00', billPayments: 0 });
  });

  it('com cartão e só pagamentos de fatura visíveis (filtro), totais zerados e todos contados como fora', () => {
    expect(summarize(mixed.filter((t) => t.category === 'CREDIT_CARD_PAYMENT'), true))
      .toEqual({ count: 2, inflows: '0.00', outflows: '0.00', billPayments: 2 });
  });

  it('sem saber se há cartão (contas indisponíveis), pagamento de fatura deixa Entradas e Saídas indeterminadas', () => {
    expect(summarize(mixed, null)).toEqual({ count: 4, inflows: null, outflows: null, billPayments: 0 });
  });

  it('sem saber se há cartão, mas sem pagamento de fatura, o resumo é calculável', () => {
    expect(summarize([tx('4500.00', 'INCOME'), tx('-1000.00', 'SHOPPING', 'card')], null))
      .toEqual({ count: 2, inflows: '4500.00', outflows: '1000.00', billPayments: 0 });
  });

  it('sem pagamento de fatura, soma entradas e saídas em centavos exatos', () => {
    expect(summarize([tx('0.10', 'INCOME'), tx('0.20', 'OTHER'), tx('-0.30', 'GROCERIES')], true))
      .toEqual({ count: 3, inflows: '0.30', outflows: '0.30', billPayments: 0 });
  });
});
