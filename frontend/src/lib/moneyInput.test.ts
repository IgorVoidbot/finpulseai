import { parseMoneyInput } from './moneyInput';

describe('parseMoneyInput', () => {
  it.each([
    ['4.500,00', '4500.00'],
    ['4500', '4500.00'],
    ['4.500', '4500.00'],
    ['R$ 89,9', '89.90'],
    ['0,5', '0.50'],
    ['1.234.567,89', '1234567.89'],
    ['4500.5', '4500.50'],
    ['007', '7.00'],
    ['0', '0.00'],
    ['4.50', '4.50'], // ponto + 2 dígitos não pode ser milhar (exige 3): é decimal
  ])('%s → %s', (input, expected) => {
    expect(parseMoneyInput(input)).toBe(expected);
  });

  it.each(['', 'abc', '1,234', '12,345', '1.23.4', '10,555', '--1'])('rejeita "%s"', (input) => {
    expect(parseMoneyInput(input)).toBeNull();
  });

  it('negativo só quando permitido (ex.: conta no cheque especial)', () => {
    expect(parseMoneyInput('-120,50')).toBeNull();
    expect(parseMoneyInput('-120,50', { allowNegative: true })).toBe('-120.50');
    expect(parseMoneyInput('-0', { allowNegative: true })).toBe('0.00');
  });
});
