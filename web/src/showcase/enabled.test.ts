import { afterEach, describe, expect, it, vi } from 'vitest';
import { isShowcaseEnabled } from './enabled';

afterEach(() => {
  vi.unstubAllEnvs();
});

describe('activation de la vitrine', () => {
  it('est active en développement', () => {
    vi.stubEnv('DEV', true);
    vi.stubEnv('MODE', 'development');
    vi.stubEnv('VITE_DESIGN_SYSTEM_SHOWCASE', '');
    expect(isShowcaseEnabled()).toBe(true);
  });

  it('est active en mode démonstration', () => {
    vi.stubEnv('DEV', false);
    vi.stubEnv('MODE', 'demo');
    vi.stubEnv('VITE_DESIGN_SYSTEM_SHOWCASE', '');
    expect(isShowcaseEnabled()).toBe(true);
  });

  it('est active avec le drapeau explicite de démonstration', () => {
    vi.stubEnv('DEV', false);
    vi.stubEnv('MODE', 'production');
    vi.stubEnv('VITE_DESIGN_SYSTEM_SHOWCASE', 'true');
    expect(isShowcaseEnabled()).toBe(true);
  });

  it('n’est pas exposée dans le build de production standard', () => {
    vi.stubEnv('DEV', false);
    vi.stubEnv('MODE', 'production');
    vi.stubEnv('VITE_DESIGN_SYSTEM_SHOWCASE', '');
    expect(isShowcaseEnabled()).toBe(false);
  });
});
