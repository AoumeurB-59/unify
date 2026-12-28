import { afterEach, describe, expect, it } from 'vitest';
import { apiConfig } from '../api/config';
import {
  DESIGN_SYSTEM_FONT_FACE_STYLE_ID,
  FONT_CATALOG,
  applyCatalogFonts,
  dynamicFontFamily,
  dynamicFontStack,
  fontFileUrl,
  getFontDefinition,
  getKnownFontKeys,
  isFontKey,
  isFontKeyForCategory,
  resetFontRegistry,
} from './fonts';
import type { DesignSystemCatalogFont } from './types';

const MANROPE: DesignSystemCatalogFont = {
  key: 'manrope',
  label: 'Manrope',
  category: 'latin',
  builtIn: false,
  version: '3f2a9c1b7de4',
};

const NAWAR: DesignSystemCatalogFont = {
  key: 'nawar',
  label: 'Nawar',
  category: 'arabic',
  builtIn: false,
  version: 'abc123def456',
};

const CODE: DesignSystemCatalogFont = {
  key: 'code',
  label: 'Code',
  category: 'mono',
  builtIn: false,
  version: '0123456789ab',
};

afterEach(() => {
  resetFontRegistry();
});

describe('registre fusionné des polices', () => {
  it('conserve les polices livrées et leurs piles existantes', () => {
    expect(isFontKey('geist')).toBe(true);
    expect(isFontKeyForCategory('inter', 'latin')).toBe(true);
    expect(isFontKeyForCategory('cairo', 'arabic')).toBe(true);
    expect(isFontKeyForCategory('geist', 'arabic')).toBe(false);
    expect(getFontDefinition('geist')?.stack).toBe(FONT_CATALOG.geist?.stack);
    expect(getKnownFontKeys()).toEqual(Object.keys(FONT_CATALOG));
    expect(isFontKey('manrope')).toBe(false);
  });

  it('fusionne les polices dynamiques avec famille générée et repli par catégorie', () => {
    applyCatalogFonts([MANROPE, NAWAR, CODE]);

    expect(isFontKey('manrope')).toBe(true);
    expect(isFontKeyForCategory('manrope', 'latin')).toBe(true);
    expect(isFontKeyForCategory('manrope', 'arabic')).toBe(false);

    const manrope = getFontDefinition('manrope');
    expect(manrope).toMatchObject({
      key: 'manrope',
      label: 'Manrope',
      category: 'latin',
    });
    expect(manrope?.stack).toContain("'UnifyFont-manrope'");
    expect(manrope?.stack).toContain('Segoe UI');
    expect(manrope?.stack).toContain('sans-serif');

    const nawar = getFontDefinition('nawar');
    expect(nawar?.stack).toContain("'UnifyFont-nawar'");
    expect(nawar?.stack).toContain('Noto Sans Arabic');
    expect(nawar?.stack).toContain('sans-serif');

    const code = getFontDefinition('code');
    expect(code?.stack).toContain("'UnifyFont-code'");
    expect(code?.stack).toContain('monospace');
    expect(dynamicFontFamily('manrope')).toBe('UnifyFont-manrope');
    expect(dynamicFontStack('manrope', 'latin')).toBe(manrope?.stack);
    expect(getKnownFontKeys()).toContain('manrope');
    expect(getKnownFontKeys()).toContain('nawar');
    expect(getKnownFontKeys()).toContain('code');
  });

  it('ignore toute pile fournie par l’utilisateur et protège les polices livrées', () => {
    applyCatalogFonts([
      { ...MANROPE, stack: 'Comic Sans MS' } as DesignSystemCatalogFont,
      { key: 'geist', label: 'Geist pirate', category: 'arabic', builtIn: false, version: 'x' },
      { key: 'Bad_Key', label: 'Invalide', category: 'latin', builtIn: false, version: 'x' },
    ]);

    const manrope = getFontDefinition('manrope');
    expect(manrope?.stack).toContain("'UnifyFont-manrope'");
    expect(manrope?.stack).not.toContain('Comic Sans');
    expect(getFontDefinition('geist')?.label).toBe('Geist');
    expect(getFontDefinition('geist')?.category).toBe('latin');
    expect(getFontDefinition('Bad_Key')).toBeUndefined();
  });

  it('retire les polices absentes du nouveau catalogue et après réinitialisation', () => {
    applyCatalogFonts([MANROPE, NAWAR]);
    expect(isFontKey('manrope')).toBe(true);
    expect(isFontKey('nawar')).toBe(true);

    applyCatalogFonts([CODE]);
    expect(isFontKey('manrope')).toBe(false);
    expect(isFontKey('nawar')).toBe(false);
    expect(isFontKey('code')).toBe(true);

    resetFontRegistry();
    expect(isFontKey('code')).toBe(false);
    expect(isFontKey('geist')).toBe(true);
  });

  it('ignore les entrées livrées du catalogue pour le registre dynamique', () => {
    applyCatalogFonts([
      { key: 'geist', label: 'Geist', category: 'latin', builtIn: true, version: '1' },
    ]);

    expect(getFontDefinition('geist')?.label).toBe('Geist');
    expect(document.getElementById(DESIGN_SYSTEM_FONT_FACE_STYLE_ID)?.textContent).toBe('');
  });

  it('construit l’URL versionnée du fichier avec la base API configurée', () => {
    expect(fontFileUrl('manrope', '3f2a9c1b7de4')).toBe(
      `${apiConfig.baseUrl}/api/v1/design-system/fonts/manrope/file?v=3f2a9c1b7de4`,
    );
    expect(fontFileUrl('a b', 'v/1')).toBe(
      `${apiConfig.baseUrl}/api/v1/design-system/fonts/a%20b/file?v=v%2F1`,
    );
  });
});
