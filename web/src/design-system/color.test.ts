import { describe, expect, it } from 'vitest';
import { contrastRatio, deriveOnColor, isHexColor, relativeLuminance } from './color';

describe('couleurs du design system', () => {
  it('accepte uniquement les couleurs hexadécimales #RRGGBB strictes', () => {
    expect(isHexColor('#4338CA')).toBe(true);
    expect(isHexColor('#9a3412')).toBe(true);
    expect(isHexColor('#FFF')).toBe(false);
    expect(isHexColor('4338CA')).toBe(false);
    expect(isHexColor('#4338CAFF')).toBe(false);
    expect(isHexColor('#GGGGGG')).toBe(false);
    expect(isHexColor(' #4338CA ')).toBe(false);
  });

  it('calcule la luminance relative WCAG et un contraste symétrique', () => {
    expect(relativeLuminance('#000000')).toBe(0);
    expect(relativeLuminance('#FFFFFF')).toBe(1);
    expect(relativeLuminance('#808080')).toBeCloseTo(0.21586, 4);
    expect(contrastRatio('#000000', '#FFFFFF')).toBeCloseTo(21, 5);
    expect(contrastRatio('#FFFFFF', '#000000')).toBeCloseTo(21, 5);
    expect(contrastRatio('#4338CA', '#FFFFFF')).toBeCloseTo(7.9, 1);
  });

  it('dérive la couleur de texte lisible par luminance', () => {
    expect(deriveOnColor('#4338CA')).toBe('#FFFFFF');
    expect(deriveOnColor('#000000')).toBe('#FFFFFF');
    expect(deriveOnColor('#A5B4FC')).toBe('#000000');
    expect(deriveOnColor('#FFFFFF')).toBe('#000000');
    expect(deriveOnColor('#F0B27A')).toBe('#000000');
  });
});
