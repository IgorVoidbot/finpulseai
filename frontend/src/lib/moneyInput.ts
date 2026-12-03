/**
 * Converte o que a pessoa digita ("4.500,00", "4500", "R$ 89,9", "-120,50") na string decimal canônica que a
 * API espera ("4500.00"). Só manipulação de texto: nenhum float, nenhuma aritmética.
 * Retorna null se o texto não for um valor válido com até 2 casas decimais.
 */
export function parseMoneyInput(raw: string, { allowNegative = false } = {}): string | null {
  let s = raw.replace(/R\$/gi, '').replace(/[\s\u00a0]/g, '');
  if (s === '') return null;
  let negative = false;
  if (s.startsWith('-')) {
    if (!allowNegative) return null;
    negative = true;
    s = s.slice(1);
  }
  // Padrão brasileiro: ponto = milhar, vírgula = decimal. Aceita também "4500.5" (ponto decimal único).
  if (s.includes(',')) {
    if (!/^\d{1,3}(\.\d{3})*,\d{0,2}$|^\d+,\d{0,2}$/.test(s)) return null;
    s = s.replace(/\./g, '').replace(',', '.');
  } else if (/^\d{1,3}(\.\d{3})+$/.test(s)) {
    s = s.replace(/\./g, ''); // "4.500" = quatro mil e quinhentos
  } else if (!/^\d+(\.\d{1,2})?$/.test(s)) {
    return null;
  }
  const [intPart = '0', frac = ''] = s.split('.');
  const integer = intPart.replace(/^0+(?=\d)/, '');
  const canonical = `${integer}.${(frac + '00').slice(0, 2)}`;
  return negative && canonical !== '0.00' ? `-${canonical}` : canonical;
}

/** Caminho inverso, para preencher um campo na edição: "-1234.5" → "-1.234,50". Só texto. */
export function toMoneyInputText(decimal: string): string {
  const negative = decimal.startsWith('-');
  const [int = '0', frac = ''] = decimal.replace('-', '').split('.');
  return `${negative ? '-' : ''}${int.replace(/\B(?=(\d{3})+(?!\d))/g, '.')},${(frac + '00').slice(0, 2)}`;
}
