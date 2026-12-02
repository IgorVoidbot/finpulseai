import { formatBRL, formatDate, formatPercent, signOf } from './format';

describe('formatBRL', () => {
  it.each([
    ['1234.56', 'R$ 1.234,56'],
    ['0.00', 'R$ 0,00'],
    ['0.01', 'R$ 0,01'],
    ['-1934.10', '-R$ 1.934,10'],
    ['9999999999999999.99', 'R$ 9.999.999.999.999.999,99'],
  ])('%s → %s', (input, expected) => {
    expect(formatBRL(input)).toBe(expected);
  });

  it('formata a string como decimal exato, sem perda de float', () => {
    // 0.1 + 0.2 em float seria 0.30000000000000004; aqui nunca há aritmética.
    expect(formatBRL('0.30')).toBe('R$ 0,30');
    // Valor acima da precisão de double (2^53) preservado.
    expect(formatBRL('90071992547409.93')).toBe('R$ 90.071.992.547.409,93');
  });

  it('trata ausência e rejeita lixo', () => {
    expect(formatBRL(null)).toBe('—');
    expect(formatBRL(undefined)).toBe('—');
    expect(() => formatBRL('1,23')).toThrow();
  });
});

describe('formatPercent / signOf / formatDate', () => {
  it('formata frações como percentual', () => {
    expect(formatPercent('0.15000000')).toBe('15%');
    expect(formatPercent('0.14899981')).toBe('14,9%');
  });

  it('sinal sem conversão numérica', () => {
    expect(signOf('-0.01')).toBe(-1);
    expect(signOf('0.00')).toBe(0);
    expect(signOf('-0.00')).toBe(0);
    expect(signOf('12')).toBe(1);
  });

  it('data ISO como dia civil (sem deslocamento de fuso)', () => {
    expect(formatDate('2026-03-10')).toBe('10/03/2026');
    expect(formatDate('2026-12-31')).toBe('31/12/2026');
  });
});
