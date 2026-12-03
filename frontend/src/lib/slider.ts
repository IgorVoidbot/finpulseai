export const SLIDER_MIN = 10;
/** Teto padrão do slider do simulador; cresce quando o aporte sugerido for maior (ver sliderMax). */
export const SLIDER_MAX = 2000;
export const SLIDER_STEP = 10;

/*
 * Number() aqui só define a escala do controle deslizante (geometria da UI). O valor simulado e exibido continua
 * sendo a string decimal: a original do backend, ou "<inteiro>.00" escolhido no slider.
 */
/** Teto do slider: nunca abaixo de R$ 2.000 e sempre acima do aporte sugerido (arredondado para cima a R$ 100). */
export function sliderMax(initialMonthly: string): number {
  const value = Number(initialMonthly);
  return Number.isFinite(value) ? Math.max(SLIDER_MAX, Math.ceil(value / 100) * 100) : SLIDER_MAX;
}
