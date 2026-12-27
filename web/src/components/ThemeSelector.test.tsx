import { act, fireEvent, render, screen, within } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import {
  resetActiveDesignSystem,
  setDesignSystemBootstrap,
  setDesignSystemCatalog,
} from '../design-system/active';
import { DESIGN_THEME_STORAGE_KEY } from '../design-system/selection';
import { LANGUAGE_STORAGE_KEY } from '../i18n/translations';
import { PreferencesProvider } from '../preferences/PreferencesProvider';
import {
  AMETHYSTE_THEME,
  FORET_THEME,
  OCEAN_THEME,
  makeCatalog,
  resolvedTheme,
} from '../test/designSystemCatalog';
import { AppHeader } from './AppHeader';
import { AppShell } from './AppShell';

const SORTED_THEMES = [AMETHYSTE_THEME, FORET_THEME, OCEAN_THEME];

function bootstrapThemes(themes = SORTED_THEMES) {
  setDesignSystemBootstrap({
    fallbackConfig: resolvedTheme({ shape: { radius: 2 } }),
    catalog: makeCatalog(themes, themes.includes(OCEAN_THEME) ? 'ocean' : null),
  });
}

function optionEntries(select: HTMLElement): [string, string][] {
  return Array.from(select.querySelectorAll('option')).map((option) => [
    option.value,
    option.textContent,
  ]);
}

beforeEach(() => {
  window.localStorage.clear();
  resetActiveDesignSystem();
  document.documentElement.lang = 'fr';
  document.documentElement.dir = 'ltr';
  document.documentElement.removeAttribute('data-theme');
  document.documentElement.removeAttribute('style');
});

afterEach(() => {
  resetActiveDesignSystem();
  vi.restoreAllMocks();
});

describe('sélecteur de thème du design system', () => {
  it('propose le thème par défaut et chaque thème dans l’en-tête anonyme et applique le choix', () => {
    bootstrapThemes();
    render(
      <PreferencesProvider>
        <AppHeader />
      </PreferencesProvider>,
    );

    const select = screen.getByLabelText('Thème');
    expect(select).toHaveValue('');
    expect(optionEntries(select)).toEqual([
      ['', 'Thème par défaut (Océan)'],
      ['amethyste', 'Améthyste'],
      ['foret', 'Forêt'],
      ['ocean', 'Océan'],
    ]);
    expect(document.documentElement.style.getPropertyValue('--color-primary')).toBe('#0B6E99');

    fireEvent.change(select, { target: { value: 'foret' } });
    expect(select).toHaveValue('foret');
    expect(window.localStorage.getItem(DESIGN_THEME_STORAGE_KEY)).toBe('foret');
    expect(document.documentElement.style.getPropertyValue('--color-primary')).toBe('#166534');
    expect(document.documentElement.style.getPropertyValue('--radius')).toBe('1rem');

    fireEvent.click(screen.getByRole('button', { name: 'Passer au thème sombre' }));
    expect(document.documentElement.dataset.theme).toBe('dark');
    expect(document.documentElement.style.getPropertyValue('--color-primary')).toBe('#86E0A0');
    expect(select).toHaveValue('foret');

    fireEvent.change(select, { target: { value: '' } });
    expect(select).toHaveValue('');
    expect(window.localStorage.getItem(DESIGN_THEME_STORAGE_KEY)).toBeNull();
    expect(document.documentElement.style.getPropertyValue('--color-primary')).toBe('#5CC8F0');
    expect(document.documentElement.style.getPropertyValue('--radius')).toBe('0.5rem');
  });

  it('localise le libellé et l’option par défaut en arabe RTL', () => {
    window.localStorage.setItem(LANGUAGE_STORAGE_KEY, 'ar');
    bootstrapThemes();
    render(
      <PreferencesProvider>
        <AppHeader />
      </PreferencesProvider>,
    );

    const select = screen.getByLabelText('المظهر');
    expect(document.documentElement.dir).toBe('rtl');
    expect(optionEntries(select)).toEqual([
      ['', 'المظهر الافتراضي (Océan)'],
      ['amethyste', 'Améthyste'],
      ['foret', 'Forêt'],
      ['ocean', 'Océan'],
    ]);

    fireEvent.change(select, { target: { value: 'amethyste' } });
    expect(document.documentElement.style.getPropertyValue('--color-primary')).toBe('#6D28D9');
    expect(document.documentElement.style.getPropertyValue('--font-family-base')).toContain(
      'Cairo',
    );
  });

  it('utilise l’option « Thème par défaut » sans libellé quand aucun défaut valide n’est désigné', () => {
    setDesignSystemBootstrap({
      fallbackConfig: resolvedTheme(),
      catalog: makeCatalog([AMETHYSTE_THEME, FORET_THEME], null),
    });
    render(
      <PreferencesProvider>
        <AppHeader />
      </PreferencesProvider>,
    );

    const select = screen.getByLabelText('Thème');
    expect(optionEntries(select)[0]).toEqual(['', 'Thème par défaut']);
    expect(optionEntries(select)).toHaveLength(3);
  });

  it('masque le sélecteur quand le catalogue ne contient pas plus d’un thème', () => {
    bootstrapThemes([]);
    const empty = render(
      <PreferencesProvider>
        <AppHeader />
      </PreferencesProvider>,
    );
    expect(screen.queryByLabelText('Thème')).not.toBeInTheDocument();
    empty.unmount();

    resetActiveDesignSystem();
    setDesignSystemBootstrap({
      fallbackConfig: resolvedTheme(),
      catalog: makeCatalog([FORET_THEME], null),
    });
    render(
      <PreferencesProvider>
        <AppHeader />
      </PreferencesProvider>,
    );
    expect(screen.queryByLabelText('Thème')).not.toBeInTheDocument();
  });

  it('affiche le sélecteur dans la barre supérieure de la coquille authentifiée', () => {
    bootstrapThemes();
    render(
      <PreferencesProvider>
        <AppShell
          userName="Marie Dupont"
          profiles={['ADMINISTRATEUR']}
          route={{ name: 'dashboard' }}
          onNavigate={vi.fn()}
          onLogout={vi.fn()}
          canManagePersons
          canManagePermissions
          canViewAudit
          canManageDesignSystem
        >
          <h2>Contenu de la page</h2>
        </AppShell>
      </PreferencesProvider>,
    );

    const banner = screen.getByRole('banner');
    const select = within(banner).getByLabelText('Thème');
    expect(screen.getAllByLabelText('Thème')).toHaveLength(1);
    expect(optionEntries(select)[0]).toEqual(['', 'Thème par défaut (Océan)']);

    fireEvent.change(select, { target: { value: 'amethyste' } });
    expect(select).toHaveValue('amethyste');
    expect(window.localStorage.getItem(DESIGN_THEME_STORAGE_KEY)).toBe('amethyste');
    expect(document.documentElement.style.getPropertyValue('--color-primary')).toBe('#6D28D9');
  });

  it('actualise le sélecteur et le thème appliqué quand le catalogue actif change', () => {
    bootstrapThemes();
    render(
      <PreferencesProvider>
        <AppHeader />
      </PreferencesProvider>,
    );
    const select = screen.getByLabelText('Thème');
    fireEvent.change(select, { target: { value: 'amethyste' } });
    expect(document.documentElement.style.getPropertyValue('--color-primary')).toBe('#6D28D9');

    act(() => {
      setDesignSystemCatalog(
        makeCatalog(
          [
            { ...FORET_THEME, isDefault: true },
            { ...OCEAN_THEME, isDefault: false },
          ],
          'foret',
        ),
      );
    });

    const updatedSelect = screen.getByLabelText('Thème');
    expect(updatedSelect).toHaveValue('');
    expect(optionEntries(updatedSelect)).toEqual([
      ['', 'Thème par défaut (Forêt)'],
      ['foret', 'Forêt'],
      ['ocean', 'Océan'],
    ]);
    expect(window.localStorage.getItem(DESIGN_THEME_STORAGE_KEY)).toBeNull();
    expect(document.documentElement.style.getPropertyValue('--color-primary')).toBe('#166534');
  });
});
