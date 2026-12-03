import { SLIDER_MAX, sliderMax } from './slider';

describe('sliderMax', () => {
  it('nunca fica abaixo de R$ 2.000', () => {
    expect(sliderMax('300.00')).toBe(SLIDER_MAX);
    expect(sliderMax('2000.00')).toBe(2000);
  });
  it('acompanha o aporte sugerido, arredondando para cima a R$ 100', () => {
    expect(sliderMax('4464.08')).toBe(4500);
    expect(sliderMax('4500.00')).toBe(4500);
    expect(sliderMax('2000.01')).toBe(2100);
  });
});
