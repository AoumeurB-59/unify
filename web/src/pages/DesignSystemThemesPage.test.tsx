import { act, fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import {
  DesignSystemApiError,
  type DesignSystemApi,
  type DesignSystemCatalogResponse,
  type DesignSystemFont,
  type DesignSystemTheme,
} from '../api/designSystem';
import {
  getDesignSystemBootstrap,
  resetActiveDesignSystem,
  setDesignSystemBootstrap,
  setDesignSystemCatalog,
} from '../design-system/active';
import { DESIGN_SYSTEM_FONT_FACE_STYLE_ID, isFontKey } from '../design-system/fonts';
import { DESIGN_THEME_STORAGE_KEY } from '../design-system/selection';
import { resolveDesignSystemOverride } from '../design-system/resolve';
import { LANGUAGE_STORAGE_KEY } from '../i18n/translations';
import type { Language } from '../i18n/translations';
import { PreferencesProvider } from '../preferences/PreferencesProvider';
import { catalogTheme, makeCatalog, resolvedTheme } from '../test/designSystemCatalog';
import {
  TEST_DESIGN_SYSTEM_FONTS,
  TEST_DESIGN_SYSTEM_THEMES,
  makeDesignSystemApi,
  makeDesignSystemCatalogResponse,
  makeDesignSystemFont,
  makeDesignSystemTheme,
} from '../test/fixtures';
import { DesignSystemThemesPage } from './DesignSystemThemesPage';

const ACCESS_TOKEN = 'jeton-admin';

const VALID_OVERRIDE = {
  schemaVersion: 1,
  shape: { radius: 1 },
};
const VALID_JSON = JSON.stringify(VALID_OVERRIDE);

const IMPORTED_THEME = makeDesignSystemTheme({
  key: '00000000-0000-7000-8000-000000000077',
  label: 'Thème importé',
  builtIn: false,
  isDefault: false,
  config: VALID_OVERRIDE,
});
const THEMES_WITH_IMPORTED = [...TEST_DESIGN_SYSTEM_THEMES, IMPORTED_THEME];

const IMPORTED_FONT = makeDesignSystemFont({
  key: 'manrope',
  label: 'Manrope',
  category: 'latin',
  builtIn: false,
  version: '3f2a9c1b7de4',
});
const FONTS_WITH_IMPORTED: DesignSystemFont[] = [...TEST_DESIGN_SYSTEM_FONTS, IMPORTED_FONT];

function themesWithDefault(defaultKey: string, themes: DesignSystemTheme[]): DesignSystemTheme[] {
  return themes.map((theme) => ({ ...theme, isDefault: theme.key === defaultKey }));
}

function catalogResponse(
  defaultKey: string,
  themes: DesignSystemTheme[],
): DesignSystemCatalogResponse {
  return makeDesignSystemCatalogResponse({
    defaultThemeKey: defaultKey,
    themes: themesWithDefault(defaultKey, themes),
  });
}

function importedThemeRow(table: HTMLElement): HTMLElement {
  return themeRow(table, 'Thème importé');
}

interface RenderOptions {
  api?: DesignSystemApi;
  language?: Language;
}

function renderPage({ api = makeDesignSystemApi(), language = 'fr' }: RenderOptions = {}) {
  window.localStorage.setItem(LANGUAGE_STORAGE_KEY, language);
  render(
    <PreferencesProvider>
      <DesignSystemThemesPage designSystemApi={api} accessToken={ACCESS_TOKEN} />
    </PreferencesProvider>,
  );
  return { api };
}

function escapeRegExp(value: string): string {
  return value.replace(/[.*+?^${}()|[\]\\]/g, '\\$&');
}

function themeRow(table: HTMLElement, label: string): HTMLElement {
  const header = within(table).getByRole('rowheader', {
    name: new RegExp(escapeRegExp(label)),
  });
  const row = header.closest('tr');
  if (row === null) {
    throw new Error(`Ligne du thème introuvable : ${label}`);
  }
  return row;
}

async function waitForThemes(api: DesignSystemApi) {
  await waitFor(() => {
    expect(api.listThemes).toHaveBeenCalledWith(ACCESS_TOKEN);
  });
  return screen.findByRole('table', { name: 'Thèmes du design system' });
}

async function waitForFonts(api: DesignSystemApi) {
  await waitFor(() => {
    expect(api.listFonts).toHaveBeenCalledWith(ACCESS_TOKEN);
  });
  return screen.findByRole('table', { name: 'Polices du design system' });
}

function fontRow(table: HTMLElement, label: string): HTMLElement {
  const cell = within(table).getByText(label, { selector: 'bdi' });
  const row = cell.closest('tr');
  if (row === null) {
    throw new Error(`Ligne de police introuvable : ${label}`);
  }
  return row;
}

function fontLabelInput(): HTMLElement {
  return screen.getByLabelText('Libellé de la police');
}

function fontKeyInput(): HTMLElement {
  return screen.getByLabelText('Clé de la police');
}

function fontCategorySelect(): HTMLElement {
  return screen.getByLabelText('Catégorie de la police');
}

function fontFileInput(): HTMLElement {
  return screen.getByLabelText('Fichier .woff2 de la police');
}

function makeWoff2File(name = 'manrope.woff2', content: string[] = ['wOF2-contenu']) {
  return new File(content, name, { type: 'font/woff2' });
}

async function fillValidFontForm({
  label = 'Manrope',
  key = 'manrope',
  category = 'latin',
  file = makeWoff2File(),
}: {
  label?: string;
  key?: string;
  category?: string;
  file?: File;
} = {}) {
  const user = userEvent.setup();
  fireEvent.change(fontLabelInput(), { target: { value: label } });
  fireEvent.change(fontKeyInput(), { target: { value: key } });
  fireEvent.change(fontCategorySelect(), { target: { value: category } });
  await user.upload(fontFileInput(), file);
}

function labelInput(): HTMLElement {
  return screen.getByLabelText('Libellé du thème');
}

function jsonInput(): HTMLElement {
  return screen.getByLabelText('Contenu JSON du thème');
}

function fillValidForm(label = 'Thème Perso', text = VALID_JSON) {
  fireEvent.change(labelInput(), { target: { value: label } });
  fireEvent.change(jsonInput(), { target: { value: text } });
}

beforeEach(() => {
  window.localStorage.clear();
  document.documentElement.lang = 'fr';
  document.documentElement.dir = 'ltr';
  resetActiveDesignSystem();
});

afterEach(() => {
  vi.restoreAllMocks();
});

describe('liste des thèmes du design system', () => {
  it('affiche un chargement puis la liste, les badges et les aperçus clair et sombre', async () => {
    let resolveThemes: (themes: DesignSystemTheme[]) => void = () => undefined;
    const pending = new Promise<DesignSystemTheme[]>((resolve) => {
      resolveThemes = resolve;
    });
    const listThemes = vi.fn<DesignSystemApi['listThemes']>().mockReturnValue(pending);
    const { api } = renderPage({ api: makeDesignSystemApi({ listThemes }) });

    expect(screen.getByRole('heading', { level: 2, name: 'Design system' })).toBeInTheDocument();
    const loading = screen.getByRole('status');
    expect(loading).toHaveTextContent('Chargement des thèmes du design system…');
    expect(loading).toHaveAttribute('aria-busy', 'true');

    await act(async () => {
      resolveThemes(TEST_DESIGN_SYSTEM_THEMES);
      await pending;
    });

    expect(api.listThemes).toHaveBeenCalledWith(ACCESS_TOKEN);
    const table = await screen.findByRole('table', { name: 'Thèmes du design system' });
    expect(within(table).getByText('Améthyste')).toBeInTheDocument();
    expect(within(table).getByText('Océan')).toBeInTheDocument();
    expect(within(table).getByText('Papier & Encre')).toBeInTheDocument();
    expect(within(table).getByText('amethyste')).toBeInTheDocument();
    expect(within(table).getByText('ocean')).toBeInTheDocument();
    expect(within(table).getByText('papier-encre')).toBeInTheDocument();
    expect(within(table).getAllByText('Thème livré')).toHaveLength(3);
    expect(within(table).getAllByText('Thème par défaut')).toHaveLength(1);

    const defaultRow = themeRow(table, 'Papier & Encre');
    expect(within(defaultRow).getByText('Thème par défaut')).toBeInTheDocument();
    expect(within(defaultRow).getByText('Thème livré')).toBeInTheDocument();

    const oceanPreview = within(table).getByRole('group', { name: 'Aperçu du thème Océan' });
    expect(within(oceanPreview).getByText('Clair')).toBeInTheDocument();
    expect(within(oceanPreview).getByText('Sombre')).toBeInTheDocument();
    expect(within(oceanPreview).getByRole('img', { name: 'Primaire : #0B6E99' })).toHaveStyle({
      backgroundColor: '#0B6E99',
    });
    expect(
      within(oceanPreview).getByRole('img', { name: 'Primaire : #5CC8F0' }),
    ).toBeInTheDocument();
    expect(within(oceanPreview).getByRole('img', { name: 'Fond : #F7F5F0' })).toBeInTheDocument();
    expect(within(oceanPreview).getByRole('img', { name: 'Fond : #121110' })).toBeInTheDocument();
  });

  it('gère un thème invalide sans aperçu', async () => {
    const invalidTheme = makeDesignSystemTheme({
      key: 'casse',
      label: 'Thème Cassé',
      config: { schemaVersion: 1, light: { brand: { primary: 'pas-une-couleur' } } },
    });
    const listThemes = vi
      .fn<DesignSystemApi['listThemes']>()
      .mockResolvedValue([...TEST_DESIGN_SYSTEM_THEMES, invalidTheme]);
    const api = makeDesignSystemApi({ listThemes });
    renderPage({ api });

    const table = await waitForThemes(api);
    const row = themeRow(table, 'Thème Cassé');
    expect(within(row).getByText('Thème invalide : aperçu indisponible.')).toBeInTheDocument();
    expect(within(row).queryByRole('img')).not.toBeInTheDocument();
  });

  it('affiche un état vide quand aucun thème n’est renvoyé', async () => {
    renderPage({ api: makeDesignSystemApi({ listThemes: vi.fn().mockResolvedValue([]) }) });

    expect(await screen.findByText('Aucun thème dans le catalogue.')).toBeInTheDocument();
  });

  it('propose de réessayer après une erreur de chargement passagère', async () => {
    const listThemes = vi
      .fn<DesignSystemApi['listThemes']>()
      .mockRejectedValueOnce(new DesignSystemApiError(500, null))
      .mockResolvedValueOnce(TEST_DESIGN_SYSTEM_THEMES);
    renderPage({ api: makeDesignSystemApi({ listThemes }) });

    expect(await screen.findByRole('alert')).toHaveTextContent(
      'Impossible de charger les thèmes du design system.',
    );
    fireEvent.click(screen.getByRole('button', { name: 'Réessayer' }));

    expect(
      await screen.findByRole('table', { name: 'Thèmes du design system' }),
    ).toBeInTheDocument();
    expect(listThemes).toHaveBeenCalledTimes(2);
  });

  it('affiche un refus d’accès quand la liste est interdite', async () => {
    const listThemes = vi
      .fn<DesignSystemApi['listThemes']>()
      .mockRejectedValue(new DesignSystemApiError(403, 'ACCESS_DENIED'));
    renderPage({ api: makeDesignSystemApi({ listThemes }) });

    expect(await screen.findByRole('alert')).toHaveTextContent(
      'Accès refusé. La gestion des thèmes est réservée aux administrateurs.',
    );
    expect(screen.queryByRole('button', { name: 'Réessayer' })).not.toBeInTheDocument();
    expect(screen.queryByLabelText('Libellé du thème')).not.toBeInTheDocument();
  });
});

describe('import d’un thème par collage', () => {
  it('valide et prévisualise un thème référençant une police importée du catalogue actif', async () => {
    setDesignSystemCatalog(
      makeCatalog(
        [
          catalogTheme({
            key: 'papier-encre',
            label: 'Papier & Encre',
            isDefault: true,
          }),
        ],
        'papier-encre',
        [
          {
            key: 'manrope',
            label: 'Manrope',
            category: 'latin',
            builtIn: false,
            version: '3f2a9c1b7de4',
          },
        ],
      ),
    );
    const { api } = renderPage();
    await waitForThemes(api);
    const config = { schemaVersion: 1, typography: { latin: 'manrope' } };
    fillValidForm('Police importée', JSON.stringify(config));

    expect(screen.queryByText('Diagnostics du thème')).not.toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: 'Importer le thème' }));

    await waitFor(() => {
      expect(api.importTheme).toHaveBeenCalledWith(ACCESS_TOKEN, {
        label: 'Police importée',
        config,
      });
    });
  });

  it('importe un JSON collé valide, ajoute le thème à la liste et affiche un statut', async () => {
    const { api } = renderPage();
    await waitForThemes(api);
    fillValidForm();

    fireEvent.click(screen.getByRole('button', { name: 'Importer le thème' }));

    await waitFor(() => {
      expect(api.importTheme).toHaveBeenCalledWith(ACCESS_TOKEN, {
        label: 'Thème Perso',
        config: VALID_OVERRIDE,
      });
    });
    const table = screen.getByRole('table', { name: 'Thèmes du design system' });
    expect(await within(table).findByText('Thème Perso')).toBeInTheDocument();
    const status = await screen.findByRole('status');
    expect(status).toHaveTextContent('Le thème « Thème Perso » a été importé.');
    expect(labelInput()).toHaveValue('');
    expect(jsonInput()).toHaveValue('');
    expect(within(table).getAllByText('Thème livré')).toHaveLength(3);
    await waitFor(() => {
      expect(api.listThemes).toHaveBeenCalledTimes(2);
    });
    await waitFor(() => {
      expect(api.getCatalog).toHaveBeenCalledTimes(1);
    });
    expect(getDesignSystemBootstrap().catalog.defaultThemeKey).toBe('papier-encre');
    expect(getDesignSystemBootstrap().catalog.themes).toHaveLength(3);
  });

  it('conserve le thème importé si le rechargement de la liste échoue', async () => {
    const listThemes = vi
      .fn<DesignSystemApi['listThemes']>()
      .mockResolvedValueOnce(TEST_DESIGN_SYSTEM_THEMES)
      .mockRejectedValueOnce(new Error('réseau'));
    const { api } = renderPage({ api: makeDesignSystemApi({ listThemes }) });
    await waitForThemes(api);
    fillValidForm();

    fireEvent.click(screen.getByRole('button', { name: 'Importer le thème' }));

    const table = screen.getByRole('table', { name: 'Thèmes du design system' });
    expect(await within(table).findByText('Thème Perso')).toBeInTheDocument();
    await waitFor(() => {
      expect(listThemes).toHaveBeenCalledTimes(2);
    });
    expect(within(table).getByText('Thème Perso')).toBeInTheDocument();
  });

  it('affiche l’état d’import en cours et désactive le bouton', async () => {
    let resolveImport: (theme: DesignSystemTheme) => void = () => undefined;
    const pending = new Promise<DesignSystemTheme>((resolve) => {
      resolveImport = resolve;
    });
    const importTheme = vi.fn<DesignSystemApi['importTheme']>().mockReturnValue(pending);
    const api = makeDesignSystemApi({ importTheme });
    renderPage({ api });
    await waitForThemes(api);
    fillValidForm();

    fireEvent.click(screen.getByRole('button', { name: 'Importer le thème' }));

    const submitting = await screen.findByRole('button', { name: 'Import en cours…' });
    expect(submitting).toBeDisabled();
    resolveImport(
      makeDesignSystemTheme({
        key: '00000000-0000-7000-8000-000000000099',
        label: 'Thème Perso',
        builtIn: false,
        isDefault: false,
        config: VALID_OVERRIDE,
      }),
    );
    expect(await screen.findByRole('status')).toHaveTextContent(
      'Le thème « Thème Perso » a été importé.',
    );
  });
});

describe('import d’un thème par fichier', () => {
  it('lit un fichier .json, pré-remplit le libellé sans extension et importe', async () => {
    const user = userEvent.setup();
    const { api } = renderPage();
    await waitForThemes(api);
    const file = new File([VALID_JSON], 'foret-perso.json', { type: 'application/json' });

    await user.upload(screen.getByLabelText('Fichier JSON du thème'), file);

    await waitFor(() => {
      expect(jsonInput()).toHaveValue(VALID_JSON);
    });
    expect(labelInput()).toHaveValue('foret-perso');
    expect(screen.queryByText('Diagnostics du thème')).not.toBeInTheDocument();

    fireEvent.click(screen.getByRole('button', { name: 'Importer le thème' }));

    await waitFor(() => {
      expect(api.importTheme).toHaveBeenCalledWith(ACCESS_TOKEN, {
        label: 'foret-perso',
        config: VALID_OVERRIDE,
      });
    });
    expect(await screen.findByRole('status')).toHaveTextContent(
      'Le thème « foret-perso » a été importé.',
    );
  });

  it('ne remplace pas un libellé déjà saisi et signale une lecture impossible', async () => {
    const user = userEvent.setup();
    renderPage();
    await screen.findByRole('table', { name: 'Thèmes du design system' });
    fireEvent.change(labelInput(), { target: { value: 'Mon thème' } });
    const OriginalFileReader = window.FileReader;
    class FailingFileReader {
      onload: ((event: ProgressEvent<FileReader>) => void) | null = null;
      onerror: ((event: ProgressEvent<FileReader>) => void) | null = null;
      readAsText(): void {
        this.onerror?.(new ProgressEvent('error') as ProgressEvent<FileReader>);
      }
    }
    vi.stubGlobal('FileReader', FailingFileReader);
    const file = new File([VALID_JSON], 'autre.json', { type: 'application/json' });

    await user.upload(screen.getByLabelText('Fichier JSON du thème'), file);

    expect(await screen.findByRole('alert')).toHaveTextContent(
      'Impossible de lire le fichier sélectionné.',
    );
    const fileInput = screen.getByLabelText('Fichier JSON du thème');
    expect(fileInput).toHaveAttribute('aria-invalid', 'true');
    expect(fileInput).toHaveAccessibleDescription('Impossible de lire le fichier sélectionné.');
    expect(labelInput()).toHaveValue('Mon thème');
    expect(jsonInput()).toHaveValue('');
    vi.stubGlobal('FileReader', OriginalFileReader);

    const secondFile = new File([VALID_JSON], 'autre.json', { type: 'application/json' });
    await user.upload(screen.getByLabelText('Fichier JSON du thème'), secondFile);
    await waitFor(() => {
      expect(jsonInput()).toHaveValue(VALID_JSON);
    });
    expect(labelInput()).toHaveValue('Mon thème');
  });
});

describe('validation locale du formulaire d’import', () => {
  it('affiche les diagnostics d’une couleur invalide sans appeler l’API', async () => {
    const { api } = renderPage();
    await waitForThemes(api);
    fillValidForm(
      'Couleur invalide',
      JSON.stringify({ schemaVersion: 1, light: { brand: { primary: '#zzzzzz' } } }),
    );

    const diagnostics = await screen.findByRole('alert');
    expect(within(diagnostics).getByText('Diagnostics du thème')).toBeInTheDocument();
    expect(within(diagnostics).getByText('Clé : light.brand.primary')).toBeInTheDocument();
    expect(within(diagnostics).getByText('Code : invalid-color')).toBeInTheDocument();
    expect(
      within(diagnostics).getByText(/light\.brand\.primary doit respecter le format #RRGGBB/),
    ).toBeInTheDocument();
    expect(jsonInput()).toHaveAttribute('aria-invalid', 'true');
    expect(jsonInput()).toHaveAttribute('aria-describedby', diagnostics.id);

    fireEvent.click(screen.getByRole('button', { name: 'Importer le thème' }));
    expect(api.importTheme).not.toHaveBeenCalled();
  });

  it('affiche les diagnostics de contraste insuffisant avec le ratio', async () => {
    renderPage();
    await screen.findByRole('table', { name: 'Thèmes du design system' });
    fillValidForm(
      'Contraste faible',
      JSON.stringify({
        schemaVersion: 1,
        light: { neutral: { background: '#FFFFFF', text: '#FFFFFF' } },
      }),
    );

    const diagnostics = await screen.findByRole('alert');
    expect(within(diagnostics).getAllByText('Code : insufficient-contrast').length).toBeGreaterThan(
      0,
    );
    expect(within(diagnostics).getAllByText('Clé : light.neutral.text').length).toBeGreaterThan(0);
    expect(within(diagnostics).getAllByText(/Contraste : 1\.00:1/).length).toBeGreaterThan(0);
    expect(within(diagnostics).getAllByText(/minimum 4\.5:1/).length).toBeGreaterThan(0);
  });

  it('affiche les diagnostics d’un JSON mal formé et d’une version de schéma refusée', async () => {
    const { api } = renderPage();
    await waitForThemes(api);
    fillValidForm('Cassé', '{pas du json');

    const diagnostics = await screen.findByRole('alert');
    expect(within(diagnostics).getByText('Code : malformed-json')).toBeInTheDocument();
    expect(within(diagnostics).getByText('Clé : $')).toBeInTheDocument();

    fireEvent.change(jsonInput(), {
      target: { value: JSON.stringify({ schemaVersion: 2 }) },
    });
    expect(await screen.findByText('Code : unsupported-schema-version')).toBeInTheDocument();

    fireEvent.click(screen.getByRole('button', { name: 'Importer le thème' }));
    expect(api.importTheme).not.toHaveBeenCalled();
  });

  it('valide le libellé et le contenu JSON obligatoires sans appeler l’API', async () => {
    const { api } = renderPage();
    await waitForThemes(api);

    fireEvent.change(jsonInput(), { target: { value: VALID_JSON } });
    fireEvent.click(screen.getByRole('button', { name: 'Importer le thème' }));
    expect(await screen.findByRole('alert')).toHaveTextContent(
      'Le libellé du thème est obligatoire.',
    );
    expect(labelInput()).toHaveAttribute('aria-invalid', 'true');
    expect(api.importTheme).not.toHaveBeenCalled();

    fireEvent.change(labelInput(), { target: { value: 'a'.repeat(101) } });
    fireEvent.click(screen.getByRole('button', { name: 'Importer le thème' }));
    expect(await screen.findByRole('alert')).toHaveTextContent(
      'Le libellé du thème ne doit pas dépasser 100 caractères.',
    );
    expect(api.importTheme).not.toHaveBeenCalled();

    fireEvent.change(labelInput(), { target: { value: 'Libellé valide' } });
    fireEvent.change(jsonInput(), { target: { value: '' } });
    fireEvent.click(screen.getByRole('button', { name: 'Importer le thème' }));
    expect(await screen.findByRole('alert')).toHaveTextContent(
      'Le contenu JSON du thème est obligatoire.',
    );
    expect(api.importTheme).not.toHaveBeenCalled();
  }, 15_000);
});

describe('erreurs de l’API à l’import', () => {
  it('présente clairement les erreurs 400, 409, 403, 401 et génériques', async () => {
    const importTheme = vi
      .fn<DesignSystemApi['importTheme']>()
      .mockRejectedValueOnce(
        new DesignSystemApiError(400, 'VALIDATION_ERROR', [{ field: 'label', code: 'REQUIRED' }]),
      )
      .mockRejectedValueOnce(new DesignSystemApiError(409, 'THEME_LABEL_ALREADY_EXISTS'))
      .mockRejectedValueOnce(new DesignSystemApiError(403, 'ACCESS_DENIED'))
      .mockRejectedValueOnce(new DesignSystemApiError(401, null))
      .mockRejectedValueOnce(new DesignSystemApiError(500, null));
    renderPage({ api: makeDesignSystemApi({ importTheme }) });
    await screen.findByRole('table', { name: 'Thèmes du design system' });
    fillValidForm();

    const expectedMessages = [
      'Le libellé ou la configuration du thème est invalide.',
      'Un thème du catalogue porte déjà ce libellé.',
      'Accès refusé. La gestion des thèmes est réservée aux administrateurs.',
      'Votre session a expiré. Veuillez vous reconnecter.',
      'Impossible d’importer le thème. Réessayez plus tard.',
    ];
    for (const message of expectedMessages) {
      fireEvent.click(screen.getByRole('button', { name: 'Importer le thème' }));
      expect(await screen.findByRole('alert')).toHaveTextContent(message);
    }

    expect(importTheme).toHaveBeenCalledTimes(5);
    const table = screen.getByRole('table', { name: 'Thèmes du design system' });
    expect(within(table).queryByText('Thème Perso')).not.toBeInTheDocument();
    expect(labelInput()).toHaveValue('Thème Perso');
    expect(jsonInput()).toHaveValue(VALID_JSON);
  });
});

describe('internationalisation et accessibilité de la page', () => {
  it('affiche la page en arabe RTL avec des libellés traduits', async () => {
    renderPage({ language: 'ar' });
    await screen.findByRole('table', { name: 'مظاهر نظام التصميم' });

    expect(document.documentElement.dir).toBe('rtl');
    expect(document.documentElement.lang).toBe('ar');
    expect(screen.getByRole('heading', { level: 2, name: 'نظام التصميم' })).toBeInTheDocument();
    expect(screen.getByRole('heading', { level: 3, name: 'مظاهر الفهرس' })).toBeInTheDocument();
    expect(screen.getByRole('heading', { level: 3, name: 'استيراد مظهر' })).toBeInTheDocument();
    expect(screen.getByLabelText('عنوان المظهر')).toBeInTheDocument();
    expect(screen.getByLabelText('ملف JSON للمظهر')).toHaveAttribute('type', 'file');
    expect(screen.getByLabelText('محتوى JSON للمظهر')).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'عرض مثال على JSON المتوقع' })).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'استيراد المظهر' })).toBeInTheDocument();
    expect(screen.getAllByText('مظهر مضمّن').length).toBeGreaterThan(0);
    expect(screen.getByText('المظهر الافتراضي')).toBeInTheDocument();
  });

  it('associe chaque champ à son libellé et garde le formulaire accessible', async () => {
    renderPage();
    await screen.findByRole('table', { name: 'Thèmes du design system' });

    expect(labelInput()).toHaveAttribute('id');
    expect(jsonInput()).toHaveAttribute('id');
    const fileInput = screen.getByLabelText('Fichier JSON du thème');
    expect(fileInput).toHaveAttribute('type', 'file');
    expect(fileInput).toHaveAttribute('accept', '.json,application/json');
    expect(fileInput).toHaveAccessibleDescription('Format .json uniquement.');
    expect(fileInput).toHaveClass('cursor-pointer', 'file:cursor-pointer');
  });

  it('affiche un exemple de JSON attendu valide depuis l’icône d’information', async () => {
    renderPage();
    await screen.findByRole('table', { name: 'Thèmes du design system' });
    const user = userEvent.setup();

    const helpButton = screen.getByRole('button', {
      name: 'Afficher un exemple de JSON attendu',
    });
    await user.hover(helpButton);

    const tooltip = await screen.findByRole('tooltip');
    expect(tooltip).toHaveTextContent('Exemple de JSON attendu');
    expect(tooltip).toHaveTextContent('schemaVersion');
    const exampleText = tooltip.querySelector('code')?.textContent ?? '';
    const resolution = resolveDesignSystemOverride(JSON.parse(exampleText) as unknown);
    expect(resolution.accepted).toBe(true);
  });
});

describe('actions d’administration des thèmes', () => {
  it('propose « Définir par défaut » et « Supprimer » sur chaque thème non défaut, livré ou importé', async () => {
    const api = makeDesignSystemApi({
      listThemes: vi.fn<DesignSystemApi['listThemes']>().mockResolvedValue(THEMES_WITH_IMPORTED),
    });
    renderPage({ api });

    const table = await waitForThemes(api);
    expect(within(table).getByRole('columnheader', { name: 'Actions' })).toBeInTheDocument();

    const defaultRow = themeRow(table, 'Papier & Encre');
    expect(within(defaultRow).queryByRole('button')).not.toBeInTheDocument();
    const oceanRow = themeRow(table, 'Océan');
    expect(
      within(oceanRow).getByRole('button', { name: 'Définir par défaut le thème Océan' }),
    ).toBeInTheDocument();
    expect(
      within(oceanRow).getByRole('button', { name: 'Supprimer le thème Océan' }),
    ).toBeInTheDocument();
    const importedRow = importedThemeRow(table);
    expect(
      within(importedRow).getByRole('button', {
        name: 'Définir par défaut le thème Thème importé',
      }),
    ).toBeInTheDocument();
    expect(
      within(importedRow).getByRole('button', { name: 'Supprimer le thème Thème importé' }),
    ).toBeInTheDocument();
  });

  it('désigne un thème par défaut, affiche un statut, recharge la liste et le catalogue actif', async () => {
    const updatedThemes = themesWithDefault('ocean', THEMES_WITH_IMPORTED);
    const listThemes = vi
      .fn<DesignSystemApi['listThemes']>()
      .mockResolvedValueOnce(THEMES_WITH_IMPORTED)
      .mockResolvedValueOnce(updatedThemes);
    const getCatalog = vi
      .fn<DesignSystemApi['getCatalog']>()
      .mockResolvedValue(catalogResponse('ocean', THEMES_WITH_IMPORTED));
    const api = makeDesignSystemApi({ listThemes, getCatalog });
    renderPage({ api });
    const table = await waitForThemes(api);

    fireEvent.click(
      within(table).getByRole('button', { name: 'Définir par défaut le thème Océan' }),
    );

    await waitFor(() => {
      expect(api.setDefaultTheme).toHaveBeenCalledWith(ACCESS_TOKEN, 'ocean');
    });
    expect(await screen.findByRole('status')).toHaveTextContent(
      'Le thème « Océan » est désormais le thème par défaut.',
    );
    await waitFor(() => {
      expect(api.listThemes).toHaveBeenCalledTimes(2);
      expect(api.getCatalog).toHaveBeenCalledTimes(1);
    });
    const updatedTable = screen.getByRole('table', { name: 'Thèmes du design system' });
    expect(
      within(themeRow(updatedTable, 'Océan')).getByText('Thème par défaut'),
    ).toBeInTheDocument();
    expect(
      within(themeRow(updatedTable, 'Papier & Encre')).queryByText('Thème par défaut'),
    ).not.toBeInTheDocument();
    expect(getDesignSystemBootstrap().catalog.defaultThemeKey).toBe('ocean');
    await waitFor(() => {
      expect(screen.getByRole('heading', { name: 'Thèmes du catalogue' })).toHaveFocus();
    });
  });

  it('affiche l’état d’action en cours et désactive les actions pendant le changement de défaut', async () => {
    let resolveSetDefault: () => void = () => undefined;
    const pending = new Promise<void>((resolve) => {
      resolveSetDefault = resolve;
    });
    const setDefaultTheme = vi.fn<DesignSystemApi['setDefaultTheme']>().mockReturnValue(pending);
    const api = makeDesignSystemApi({
      listThemes: vi.fn<DesignSystemApi['listThemes']>().mockResolvedValue(THEMES_WITH_IMPORTED),
      setDefaultTheme,
    });
    renderPage({ api });
    const table = await waitForThemes(api);

    fireEvent.click(
      within(table).getByRole('button', { name: 'Définir par défaut le thème Océan' }),
    );

    const pendingButton = await screen.findByRole('button', {
      name: 'Définir par défaut le thème Océan',
    });
    expect(pendingButton).toHaveTextContent('Définition en cours…');
    expect(pendingButton).toBeDisabled();
    expect(
      within(table).getByRole('button', { name: 'Supprimer le thème Thème importé' }),
    ).toBeDisabled();

    await act(async () => {
      resolveSetDefault();
      await pending;
    });
    expect(await screen.findByRole('status')).toHaveTextContent(
      'Le thème « Océan » est désormais le thème par défaut.',
    );
  });

  it('présente clairement les erreurs 404, 403, 401 et génériques lors du changement de défaut', async () => {
    const setDefaultTheme = vi
      .fn<DesignSystemApi['setDefaultTheme']>()
      .mockRejectedValueOnce(new DesignSystemApiError(404, 'DESIGN_SYSTEM_THEME_NOT_FOUND'))
      .mockRejectedValueOnce(new DesignSystemApiError(403, 'ACCESS_DENIED'))
      .mockRejectedValueOnce(new DesignSystemApiError(401, null))
      .mockRejectedValueOnce(new DesignSystemApiError(500, null));
    const api = makeDesignSystemApi({
      listThemes: vi.fn<DesignSystemApi['listThemes']>().mockResolvedValue(THEMES_WITH_IMPORTED),
      setDefaultTheme,
    });
    renderPage({ api });
    const table = await waitForThemes(api);

    const expectedMessages = [
      'Ce thème n’existe plus dans le catalogue.',
      'Accès refusé. La gestion des thèmes est réservée aux administrateurs.',
      'Votre session a expiré. Veuillez vous reconnecter.',
      'Impossible de modifier le thème par défaut. Réessayez plus tard.',
    ];
    for (const message of expectedMessages) {
      const button = within(table).getByRole('button', {
        name: 'Définir par défaut le thème Océan',
      });
      await waitFor(() => {
        expect(button).toBeEnabled();
      });
      fireEvent.click(button);
      expect(await screen.findByRole('alert')).toHaveTextContent(message);
    }

    expect(setDefaultTheme).toHaveBeenCalledTimes(4);
    await waitFor(() => {
      expect(api.listThemes).toHaveBeenCalledTimes(2);
      expect(api.getCatalog).toHaveBeenCalledTimes(1);
    });
  });

  it('demande confirmation, annule sans appel puis supprime et recharge liste et catalogue actif', async () => {
    const listThemes = vi
      .fn<DesignSystemApi['listThemes']>()
      .mockResolvedValueOnce(THEMES_WITH_IMPORTED)
      .mockResolvedValueOnce(TEST_DESIGN_SYSTEM_THEMES);
    const getCatalog = vi
      .fn<DesignSystemApi['getCatalog']>()
      .mockResolvedValue(catalogResponse('papier-encre', TEST_DESIGN_SYSTEM_THEMES));
    const api = makeDesignSystemApi({ listThemes, getCatalog });
    renderPage({ api });
    const table = await waitForThemes(api);
    const deleteTrigger = within(table).getByRole('button', {
      name: 'Supprimer le thème Thème importé',
    });

    deleteTrigger.focus();
    fireEvent.click(deleteTrigger);
    let dialog = await screen.findByRole('dialog');
    expect(within(dialog).getByText('Supprimer le thème ?')).toBeInTheDocument();
    expect(
      within(dialog).getByText(
        'Le thème « Thème importé » sera définitivement supprimé. Les utilisateurs qui l’avaient choisi reviendront au thème par défaut.',
      ),
    ).toBeInTheDocument();
    fireEvent.click(within(dialog).getByRole('button', { name: 'Annuler' }));

    await waitFor(() => {
      expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
    });
    expect(api.deleteTheme).not.toHaveBeenCalled();
    await waitFor(() => {
      expect(deleteTrigger).toHaveFocus();
    });

    fireEvent.click(deleteTrigger);
    dialog = await screen.findByRole('dialog');
    fireEvent.click(within(dialog).getByRole('button', { name: 'Supprimer' }));

    await waitFor(() => {
      expect(api.deleteTheme).toHaveBeenCalledWith(ACCESS_TOKEN, IMPORTED_THEME.key);
    });
    expect(await screen.findByRole('status')).toHaveTextContent(
      'Le thème « Thème importé » a été supprimé.',
    );
    await waitFor(() => {
      expect(api.listThemes).toHaveBeenCalledTimes(2);
      expect(api.getCatalog).toHaveBeenCalledTimes(1);
    });
    const updatedTable = screen.getByRole('table', { name: 'Thèmes du design system' });
    expect(within(updatedTable).queryByText('Thème importé')).not.toBeInTheDocument();
    expect(getDesignSystemBootstrap().catalog.themes).toHaveLength(3);
    await waitFor(() => {
      expect(screen.getByRole('heading', { name: 'Thèmes du catalogue' })).toHaveFocus();
    });
  });

  it('supprime un thème livré non défaut, recharge la liste et le catalogue et replie la sélection locale', async () => {
    const themesWithoutOcean = TEST_DESIGN_SYSTEM_THEMES.filter((theme) => theme.key !== 'ocean');
    const listThemes = vi
      .fn<DesignSystemApi['listThemes']>()
      .mockResolvedValueOnce(TEST_DESIGN_SYSTEM_THEMES)
      .mockResolvedValueOnce(themesWithoutOcean);
    const getCatalog = vi
      .fn<DesignSystemApi['getCatalog']>()
      .mockResolvedValue(catalogResponse('papier-encre', themesWithoutOcean));
    setDesignSystemBootstrap({
      fallbackConfig: resolvedTheme(),
      catalog: makeCatalog(
        [
          catalogTheme({
            key: 'papier-encre',
            label: 'Papier & Encre',
            builtIn: true,
            isDefault: true,
            config: resolvedTheme(),
          }),
          catalogTheme({
            key: 'ocean',
            label: 'Océan',
            builtIn: true,
            config: resolvedTheme({ light: { brand: { primary: '#0B6E99' } } }),
          }),
        ],
        'papier-encre',
      ),
    });
    window.localStorage.setItem(DESIGN_THEME_STORAGE_KEY, 'ocean');
    const api = makeDesignSystemApi({ listThemes, getCatalog });
    renderPage({ api });
    const table = await waitForThemes(api);
    expect(document.documentElement.style.getPropertyValue('--color-primary')).toBe('#0B6E99');

    fireEvent.click(within(table).getByRole('button', { name: 'Supprimer le thème Océan' }));
    const dialog = await screen.findByRole('dialog');
    expect(
      within(dialog).getByText(
        'Le thème « Océan » sera définitivement supprimé. Les utilisateurs qui l’avaient choisi reviendront au thème par défaut.',
      ),
    ).toBeInTheDocument();
    fireEvent.click(within(dialog).getByRole('button', { name: 'Supprimer' }));

    await waitFor(() => {
      expect(api.deleteTheme).toHaveBeenCalledWith(ACCESS_TOKEN, 'ocean');
    });
    expect(await screen.findByRole('status')).toHaveTextContent(
      'Le thème « Océan » a été supprimé.',
    );
    await waitFor(() => {
      expect(api.listThemes).toHaveBeenCalledTimes(2);
      expect(api.getCatalog).toHaveBeenCalledTimes(1);
    });
    const updatedTable = screen.getByRole('table', { name: 'Thèmes du design system' });
    expect(within(updatedTable).queryByText('Océan')).not.toBeInTheDocument();
    expect(window.localStorage.getItem(DESIGN_THEME_STORAGE_KEY)).toBeNull();
    expect(getDesignSystemBootstrap().catalog.defaultThemeKey).toBe('papier-encre');
    expect(getDesignSystemBootstrap().catalog.themes.map((theme) => theme.key)).toEqual([
      'amethyste',
      'papier-encre',
    ]);
    await waitFor(() => {
      expect(document.documentElement.style.getPropertyValue('--color-primary')).toBe('#4338CA');
    });
  });

  it('affiche l’état de suppression en cours et désactive la confirmation', async () => {
    let resolveDelete: () => void = () => undefined;
    const pending = new Promise<void>((resolve) => {
      resolveDelete = resolve;
    });
    const deleteTheme = vi.fn<DesignSystemApi['deleteTheme']>().mockReturnValue(pending);
    const api = makeDesignSystemApi({
      listThemes: vi.fn<DesignSystemApi['listThemes']>().mockResolvedValue(THEMES_WITH_IMPORTED),
      deleteTheme,
    });
    renderPage({ api });
    const table = await waitForThemes(api);

    fireEvent.click(
      within(table).getByRole('button', { name: 'Supprimer le thème Thème importé' }),
    );
    const dialog = await screen.findByRole('dialog');
    fireEvent.click(within(dialog).getByRole('button', { name: 'Supprimer' }));

    const submitting = await within(dialog).findByRole('button', {
      name: 'Suppression en cours…',
    });
    expect(submitting).toBeDisabled();
    expect(within(dialog).getByRole('button', { name: 'Annuler' })).toBeDisabled();

    await act(async () => {
      resolveDelete();
      await pending;
    });
    expect(await screen.findByRole('status')).toHaveTextContent(
      'Le thème « Thème importé » a été supprimé.',
    );
  });

  it('présente clairement les erreurs de suppression par code', async () => {
    const deleteTheme = vi
      .fn<DesignSystemApi['deleteTheme']>()
      .mockRejectedValueOnce(new DesignSystemApiError(409, 'THEME_DEFAULT'))
      .mockRejectedValueOnce(new DesignSystemApiError(404, 'DESIGN_SYSTEM_THEME_NOT_FOUND'))
      .mockRejectedValueOnce(new DesignSystemApiError(403, 'ACCESS_DENIED'))
      .mockRejectedValueOnce(new DesignSystemApiError(401, null))
      .mockRejectedValueOnce(new DesignSystemApiError(500, null));
    const api = makeDesignSystemApi({
      listThemes: vi.fn<DesignSystemApi['listThemes']>().mockResolvedValue(THEMES_WITH_IMPORTED),
      deleteTheme,
    });
    renderPage({ api });
    const table = await waitForThemes(api);

    const expectedMessages = [
      'Le thème par défaut ne peut pas être supprimé.',
      'Ce thème n’existe plus dans le catalogue.',
      'Accès refusé. La gestion des thèmes est réservée aux administrateurs.',
      'Votre session a expiré. Veuillez vous reconnecter.',
      'Impossible de supprimer le thème. Réessayez plus tard.',
    ];
    for (const message of expectedMessages) {
      const button = within(table).getByRole('button', {
        name: 'Supprimer le thème Thème importé',
      });
      await waitFor(() => {
        expect(button).toBeEnabled();
      });
      fireEvent.click(button);
      const dialog = await screen.findByRole('dialog');
      fireEvent.click(within(dialog).getByRole('button', { name: 'Supprimer' }));
      expect(await screen.findByRole('alert')).toHaveTextContent(message);
      expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
    }

    expect(deleteTheme).toHaveBeenCalledTimes(5);
    await waitFor(() => {
      expect(api.listThemes).toHaveBeenCalledTimes(3);
      expect(api.getCatalog).toHaveBeenCalledTimes(2);
    });
  });

  it('conserve la suppression optimiste si le rechargement de la liste et du catalogue échoue', async () => {
    const previousCatalog = makeCatalog(
      [
        catalogTheme({
          key: 'papier-encre',
          label: 'Papier & Encre',
          isDefault: true,
          config: resolvedTheme(),
        }),
      ],
      'papier-encre',
    );
    setDesignSystemCatalog(previousCatalog);
    const listThemes = vi
      .fn<DesignSystemApi['listThemes']>()
      .mockResolvedValueOnce(THEMES_WITH_IMPORTED)
      .mockRejectedValueOnce(new Error('réseau'));
    const getCatalog = vi
      .fn<DesignSystemApi['getCatalog']>()
      .mockRejectedValue(new Error('réseau'));
    const api = makeDesignSystemApi({ listThemes, getCatalog });
    renderPage({ api });
    const table = await waitForThemes(api);

    fireEvent.click(
      within(table).getByRole('button', { name: 'Supprimer le thème Thème importé' }),
    );
    const dialog = await screen.findByRole('dialog');
    fireEvent.click(within(dialog).getByRole('button', { name: 'Supprimer' }));

    expect(await screen.findByRole('status')).toHaveTextContent(
      'Le thème « Thème importé » a été supprimé.',
    );
    await waitFor(() => {
      expect(api.listThemes).toHaveBeenCalledTimes(2);
      expect(api.getCatalog).toHaveBeenCalledTimes(1);
    });
    const updatedTable = screen.getByRole('table', { name: 'Thèmes du design system' });
    expect(within(updatedTable).queryByText('Thème importé')).not.toBeInTheDocument();
    expect(getDesignSystemBootstrap().catalog).toEqual(previousCatalog);
  });
});

describe('traductions arabes des actions d’administration', () => {
  it('affiche les actions et le dialogue de suppression en arabe RTL', async () => {
    const api = makeDesignSystemApi({
      listThemes: vi.fn<DesignSystemApi['listThemes']>().mockResolvedValue(THEMES_WITH_IMPORTED),
    });
    renderPage({ api, language: 'ar' });
    const table = await screen.findByRole('table', { name: 'مظاهر نظام التصميم' });

    expect(within(table).getByRole('columnheader', { name: 'الإجراءات' })).toBeInTheDocument();
    expect(
      within(table).getByRole('button', { name: 'تعيين كافتراضي: المظهر Océan' }),
    ).toBeInTheDocument();
    fireEvent.click(within(table).getByRole('button', { name: 'حذف المظهر Thème importé' }));

    const dialog = await screen.findByRole('dialog');
    expect(within(dialog).getByText('حذف المظهر؟')).toBeInTheDocument();
    expect(
      within(dialog).getByText(
        'سيُحذف المظهر «Thème importé» نهائيًا. سيعود المستخدمون الذين اختاروه إلى المظهر الافتراضي.',
      ),
    ).toBeInTheDocument();
    expect(within(dialog).getByRole('button', { name: 'حذف' })).toBeInTheDocument();
    expect(within(dialog).getByRole('button', { name: 'إلغاء' })).toBeInTheDocument();
    expect(document.documentElement.dir).toBe('rtl');
  });
});

describe('liste des polices du design system', () => {
  it('affiche les polices livrées et importées avec badges, catégories et aperçus', async () => {
    const api = makeDesignSystemApi({
      listFonts: vi.fn<DesignSystemApi['listFonts']>().mockResolvedValue(FONTS_WITH_IMPORTED),
    });
    renderPage({ api });
    const table = await waitForFonts(api);

    expect(screen.getByRole('heading', { level: 3, name: 'Polices' })).toBeInTheDocument();
    expect(within(table).getByRole('columnheader', { name: 'Police' })).toBeInTheDocument();
    expect(within(table).getByRole('columnheader', { name: 'Clé' })).toBeInTheDocument();
    expect(within(table).getByRole('columnheader', { name: 'Catégorie' })).toBeInTheDocument();
    expect(within(table).getByRole('columnheader', { name: 'Aperçu' })).toBeInTheDocument();
    expect(within(table).getByRole('columnheader', { name: 'Actions' })).toBeInTheDocument();
    expect(within(table).getAllByText('Police livrée')).toHaveLength(6);
    expect(within(table).getAllByText('Police importée')).toHaveLength(1);

    const geistRow = fontRow(table, 'Geist');
    expect(within(geistRow).getByText('Police livrée')).toBeInTheDocument();
    expect(within(geistRow).getByText('Latin')).toBeInTheDocument();
    expect(within(geistRow).getByText('geist')).toBeInTheDocument();
    expect(within(geistRow).queryByRole('button', { name: /Supprimer/ })).not.toBeInTheDocument();
    const geistPreview = within(geistRow).getByRole('group', {
      name: 'Aperçu de la police Geist',
    });
    const geistSample = within(geistPreview).getByText('Le design system Unify');
    expect(geistSample.style.fontFamily).toContain('Geist Variable');

    const cairoRow = fontRow(table, 'Cairo');
    expect(within(cairoRow).getByText('Arabe')).toBeInTheDocument();
    const cairoPreview = within(cairoRow).getByRole('group', {
      name: 'Aperçu de la police Cairo',
    });
    const cairoSample = within(cairoPreview).getByText('نظام التصميم يونيفاي');
    expect(cairoSample.style.fontFamily).toContain('Cairo Variable');

    const monoRow = fontRow(table, 'Geist Mono');
    expect(within(monoRow).getByText('Monospace')).toBeInTheDocument();
    const monoPreview = within(monoRow).getByRole('group', {
      name: 'Aperçu de la police Geist Mono',
    });
    expect(within(monoPreview).getByText('const police = "Unify";').style.fontFamily).toContain(
      'monospace',
    );

    const manropeRow = fontRow(table, 'Manrope');
    expect(within(manropeRow).getByText('Police importée')).toBeInTheDocument();
    expect(within(manropeRow).getByText('manrope')).toBeInTheDocument();
    expect(
      within(manropeRow).getByRole('button', { name: 'Supprimer la police Manrope' }),
    ).toBeInTheDocument();
    const manropePreview = within(manropeRow).getByRole('group', {
      name: 'Aperçu de la police Manrope',
    });
    expect(within(manropePreview).getByText('Le design system Unify').style.fontFamily).toContain(
      'UnifyFont-manrope',
    );
  });

  it('affiche un état vide quand aucune police n’est renvoyée', async () => {
    const api = makeDesignSystemApi({
      listFonts: vi.fn<DesignSystemApi['listFonts']>().mockResolvedValue([]),
    });
    renderPage({ api });

    expect(await screen.findByText('Aucune police dans le catalogue.')).toBeInTheDocument();
    await waitFor(() => {
      expect(api.listFonts).toHaveBeenCalledWith(ACCESS_TOKEN);
    });
  });

  it('associe chaque champ de police à son libellé et expose un fichier comme bouton accessible', async () => {
    const api = makeDesignSystemApi();
    renderPage({ api });
    await waitForFonts(api);

    expect(fontLabelInput()).toHaveAttribute('id');
    expect(fontKeyInput()).toHaveAttribute('id');
    expect(fontCategorySelect()).toHaveAttribute('id');
    expect(fontKeyInput()).toHaveAccessibleDescription(
      'Lettres minuscules, chiffres et tirets uniquement.',
    );
    const category = fontCategorySelect();
    expect(within(category).getByRole('option', { name: 'Latin' })).toHaveValue('latin');
    expect(within(category).getByRole('option', { name: 'Arabe' })).toHaveValue('arabic');
    expect(within(category).getByRole('option', { name: 'Monospace' })).toHaveValue('mono');

    const fileInput = fontFileInput();
    expect(fileInput).toHaveAttribute('type', 'file');
    expect(fileInput).toHaveAttribute('accept', '.woff2,font/woff2');
    expect(fileInput).toHaveAccessibleDescription('Format .woff2 variable, 2 Mio maximum.');
    expect(fileInput).toHaveClass('cursor-pointer', 'file:cursor-pointer');
    expect(screen.getByRole('button', { name: 'Importer la police' })).toBeInTheDocument();
  });
});

describe('import d’une police', () => {
  it('importe une police .woff2, ajoute la police, recharge la liste et le catalogue actif', async () => {
    const listFonts = vi
      .fn<DesignSystemApi['listFonts']>()
      .mockResolvedValueOnce(TEST_DESIGN_SYSTEM_FONTS)
      .mockResolvedValueOnce(FONTS_WITH_IMPORTED);
    const getCatalog = vi.fn<DesignSystemApi['getCatalog']>().mockResolvedValue(
      makeDesignSystemCatalogResponse({
        themes: TEST_DESIGN_SYSTEM_THEMES,
        fonts: FONTS_WITH_IMPORTED,
      }),
    );
    const importFont = vi.fn<DesignSystemApi['importFont']>().mockResolvedValue(IMPORTED_FONT);
    const api = makeDesignSystemApi({ listFonts, getCatalog, importFont });
    renderPage({ api });
    await waitForFonts(api);

    const file = makeWoff2File();
    await fillValidFontForm({ file });
    fireEvent.click(screen.getByRole('button', { name: 'Importer la police' }));

    await waitFor(() => {
      expect(importFont).toHaveBeenCalledTimes(1);
    });
    const importCall = importFont.mock.calls[0];
    expect(importCall?.[0]).toBe(ACCESS_TOKEN);
    expect(importCall?.[1]).toMatchObject({
      key: 'manrope',
      label: 'Manrope',
      category: 'latin',
    });
    expect(importCall?.[1].file.name).toBe('manrope.woff2');
    expect(importCall?.[1].file.size).toBe(file.size);
    expect(await screen.findByRole('status')).toHaveTextContent(
      'La police « Manrope » a été importée.',
    );
    const table = screen.getByRole('table', { name: 'Polices du design system' });
    expect(await within(table).findByText('Manrope')).toBeInTheDocument();
    expect(fontLabelInput()).toHaveValue('');
    expect(fontKeyInput()).toHaveValue('');
    expect(fontCategorySelect()).toHaveValue('');
    expect(fontFileInput()).toHaveValue('');

    await waitFor(() => {
      expect(listFonts).toHaveBeenCalledTimes(2);
      expect(getCatalog).toHaveBeenCalledTimes(1);
    });
    await waitFor(() => {
      expect(getDesignSystemBootstrap().catalog.fonts.map((font) => font.key)).toContain('manrope');
    });
    expect(isFontKey('manrope')).toBe(true);
    const style = document.getElementById(DESIGN_SYSTEM_FONT_FACE_STYLE_ID);
    expect(style?.textContent).toContain("font-family: 'UnifyFont-manrope'");
    expect(style?.textContent).toContain('fonts/manrope/file?v=3f2a9c1b7de4');
  });

  it('affiche l’état d’import en cours et désactive le bouton', async () => {
    let resolveImport: (font: DesignSystemFont) => void = () => undefined;
    const pending = new Promise<DesignSystemFont>((resolve) => {
      resolveImport = resolve;
    });
    const importFont = vi.fn<DesignSystemApi['importFont']>().mockReturnValue(pending);
    const api = makeDesignSystemApi({ importFont });
    renderPage({ api });
    await waitForFonts(api);
    await fillValidFontForm();

    fireEvent.click(screen.getByRole('button', { name: 'Importer la police' }));

    const submitting = await screen.findByRole('button', { name: 'Import en cours…' });
    expect(submitting).toBeDisabled();
    await act(async () => {
      resolveImport(IMPORTED_FONT);
      await pending;
    });
    expect(await screen.findByRole('status')).toHaveTextContent(
      'La police « Manrope » a été importée.',
    );
  });

  it('met immédiatement à jour le validateur des thèmes avec la police importée', async () => {
    const listFonts = vi
      .fn<DesignSystemApi['listFonts']>()
      .mockResolvedValueOnce(TEST_DESIGN_SYSTEM_FONTS)
      .mockResolvedValue(FONTS_WITH_IMPORTED);
    const getCatalog = vi.fn<DesignSystemApi['getCatalog']>().mockResolvedValue(
      makeDesignSystemCatalogResponse({
        themes: TEST_DESIGN_SYSTEM_THEMES,
        fonts: FONTS_WITH_IMPORTED,
      }),
    );
    const importTheme = vi.fn<DesignSystemApi['importTheme']>().mockResolvedValue(
      makeDesignSystemTheme({
        key: '00000000-0000-7000-8000-000000000098',
        label: 'Thème Manrope',
        builtIn: false,
        isDefault: false,
        config: { schemaVersion: 1, typography: { latin: 'manrope' } },
      }),
    );
    const api = makeDesignSystemApi({ listFonts, getCatalog, importTheme });
    renderPage({ api });
    await waitForFonts(api);
    fillValidForm(
      'Thème Manrope',
      JSON.stringify({ schemaVersion: 1, typography: { latin: 'manrope' } }),
    );

    expect(await screen.findByText('Diagnostics du thème')).toBeInTheDocument();
    expect(screen.getByText('Code : unknown-font')).toBeInTheDocument();

    await fillValidFontForm();
    fireEvent.click(screen.getByRole('button', { name: 'Importer la police' }));

    await waitFor(() => {
      expect(listFonts).toHaveBeenCalledTimes(2);
      expect(getCatalog).toHaveBeenCalledTimes(1);
    });
    await waitFor(() => {
      expect(screen.queryByText('Diagnostics du thème')).not.toBeInTheDocument();
    });

    fireEvent.click(screen.getByRole('button', { name: 'Importer le thème' }));
    await waitFor(() => {
      expect(importTheme).toHaveBeenCalledWith(ACCESS_TOKEN, {
        label: 'Thème Manrope',
        config: { schemaVersion: 1, typography: { latin: 'manrope' } },
      });
    });
  }, 15000);

  it('conserve la police importée si le rechargement échoue', async () => {
    const listFonts = vi
      .fn<DesignSystemApi['listFonts']>()
      .mockResolvedValueOnce(TEST_DESIGN_SYSTEM_FONTS)
      .mockRejectedValueOnce(new Error('réseau'));
    const getCatalog = vi
      .fn<DesignSystemApi['getCatalog']>()
      .mockRejectedValue(new Error('réseau'));
    const api = makeDesignSystemApi({ listFonts, getCatalog });
    renderPage({ api });
    await waitForFonts(api);
    await fillValidFontForm();

    fireEvent.click(screen.getByRole('button', { name: 'Importer la police' }));

    expect(await screen.findByRole('status')).toHaveTextContent(
      'La police « Manrope » a été importée.',
    );
    const table = screen.getByRole('table', { name: 'Polices du design system' });
    expect(await within(table).findByText('Manrope')).toBeInTheDocument();
    await waitFor(() => {
      expect(listFonts).toHaveBeenCalledTimes(2);
      expect(getCatalog).toHaveBeenCalledTimes(1);
    });
  });

  it('valide localement les champs obligatoires sans appeler l’API', async () => {
    const api = makeDesignSystemApi();
    renderPage({ api });
    await waitForFonts(api);

    fireEvent.click(screen.getByRole('button', { name: 'Importer la police' }));

    expect(await screen.findByText('Le libellé de la police est obligatoire.')).toBeInTheDocument();
    expect(screen.getByText('La clé de la police est obligatoire.')).toBeInTheDocument();
    expect(screen.getByText('La catégorie de la police est obligatoire.')).toBeInTheDocument();
    expect(screen.getByText('Le fichier de la police est obligatoire.')).toBeInTheDocument();
    expect(fontLabelInput()).toHaveAttribute('aria-invalid', 'true');
    expect(fontKeyInput()).toHaveAttribute('aria-invalid', 'true');
    expect(fontCategorySelect()).toHaveAttribute('aria-invalid', 'true');
    expect(fontFileInput()).toHaveAttribute('aria-invalid', 'true');
    expect(api.importFont).not.toHaveBeenCalled();
  });

  it('rejette localement une clé ou un libellé trop long et un fichier invalide ou trop lourd', async () => {
    const user = userEvent.setup({ applyAccept: false });
    const api = makeDesignSystemApi();
    renderPage({ api });
    await waitForFonts(api);

    fireEvent.change(fontLabelInput(), { target: { value: 'a'.repeat(101) } });
    fireEvent.change(fontKeyInput(), { target: { value: 'Manrope' } });
    fireEvent.change(fontCategorySelect(), { target: { value: 'latin' } });
    await user.upload(fontFileInput(), makeWoff2File('manrope.txt', ['pas une police']));
    fireEvent.click(screen.getByRole('button', { name: 'Importer la police' }));

    expect(
      await screen.findByText('Le libellé de la police ne doit pas dépasser 100 caractères.'),
    ).toBeInTheDocument();
    expect(
      screen.getByText('La clé doit contenir des lettres minuscules, des chiffres et des tirets.'),
    ).toBeInTheDocument();
    expect(screen.getByText('Le fichier doit être une police .woff2 valide.')).toBeInTheDocument();
    expect(api.importFont).not.toHaveBeenCalled();

    fireEvent.change(fontLabelInput(), { target: { value: 'Manrope' } });
    fireEvent.change(fontKeyInput(), { target: { value: 'a'.repeat(101) } });
    fireEvent.click(screen.getByRole('button', { name: 'Importer la police' }));
    expect(
      await screen.findByText('La clé de la police ne doit pas dépasser 100 caractères.'),
    ).toBeInTheDocument();
    expect(api.importFont).not.toHaveBeenCalled();

    fireEvent.change(fontKeyInput(), { target: { value: 'manrope' } });
    const tooLarge = new File([new Uint8Array(2 * 1024 * 1024 + 1)], 'gros.woff2', {
      type: 'font/woff2',
    });
    await user.upload(fontFileInput(), tooLarge);
    fireEvent.click(screen.getByRole('button', { name: 'Importer la police' }));
    expect(
      await screen.findByText('Le fichier de la police ne doit pas dépasser 2 Mio.'),
    ).toBeInTheDocument();
    expect(api.importFont).not.toHaveBeenCalled();
  });

  it('mappe les erreurs 400 par champ et présente un message clair par code API', async () => {
    const importFont = vi
      .fn<DesignSystemApi['importFont']>()
      .mockRejectedValueOnce(
        new DesignSystemApiError(400, 'VALIDATION_ERROR', [
          { field: 'key', code: 'INVALID_FONT_KEY' },
          { field: 'label', code: 'TOO_LONG' },
          { field: 'category', code: 'INVALID_CATEGORY' },
          { field: 'file', code: 'FILE_TOO_LARGE' },
        ]),
      )
      .mockRejectedValueOnce(new DesignSystemApiError(400, 'VALIDATION_ERROR'))
      .mockRejectedValueOnce(new DesignSystemApiError(409, 'FONT_KEY_ALREADY_EXISTS'))
      .mockRejectedValueOnce(new DesignSystemApiError(409, 'FONT_LABEL_ALREADY_EXISTS'))
      .mockRejectedValueOnce(new DesignSystemApiError(409, 'AUTRE_CONFLIT'))
      .mockRejectedValueOnce(new DesignSystemApiError(404, 'FONT_NOT_FOUND'))
      .mockRejectedValueOnce(new DesignSystemApiError(403, 'ACCESS_DENIED'))
      .mockRejectedValueOnce(new DesignSystemApiError(401, null))
      .mockRejectedValueOnce(new DesignSystemApiError(500, null));
    const api = makeDesignSystemApi({ importFont });
    renderPage({ api });
    await waitForFonts(api);
    await fillValidFontForm();

    fireEvent.click(screen.getByRole('button', { name: 'Importer la police' }));
    expect(
      await screen.findByText(
        'La clé doit contenir des lettres minuscules, des chiffres et des tirets.',
      ),
    ).toBeInTheDocument();
    expect(
      screen.getByText('Le libellé de la police ne doit pas dépasser 100 caractères.'),
    ).toBeInTheDocument();
    expect(screen.getByText('La catégorie de la police est invalide.')).toBeInTheDocument();
    expect(
      screen.getByText('Le fichier de la police ne doit pas dépasser 2 Mio.'),
    ).toBeInTheDocument();

    const expectedMessages = [
      'Les informations de la police sont invalides.',
      'Une police du catalogue utilise déjà cette clé.',
      'Une police du catalogue utilise déjà ce libellé.',
      'Cette opération entre en conflit avec le catalogue des polices.',
      'Cette police n’existe plus dans le catalogue.',
      'Accès refusé. La gestion des polices est réservée aux administrateurs.',
      'Votre session a expiré. Veuillez vous reconnecter.',
      'Impossible d’importer la police. Réessayez plus tard.',
    ];
    for (const message of expectedMessages) {
      fireEvent.click(screen.getByRole('button', { name: 'Importer la police' }));
      expect(await screen.findByText(message)).toBeInTheDocument();
    }

    expect(importFont).toHaveBeenCalledTimes(9);
    const table = screen.getByRole('table', { name: 'Polices du design system' });
    expect(within(table).queryByText('Manrope')).not.toBeInTheDocument();
    expect(fontLabelInput()).toHaveValue('Manrope');
    expect(fontKeyInput()).toHaveValue('manrope');
  }, 15000);
});

describe('suppression d’une police importée', () => {
  it('demande confirmation, annule sans appel puis supprime et recharge liste et catalogue actif', async () => {
    setDesignSystemCatalog(
      makeCatalog(
        [catalogTheme({ key: 'papier-encre', label: 'Papier & Encre', isDefault: true })],
        'papier-encre',
        [IMPORTED_FONT],
      ),
    );
    expect(isFontKey('manrope')).toBe(true);
    const listFonts = vi
      .fn<DesignSystemApi['listFonts']>()
      .mockResolvedValueOnce(FONTS_WITH_IMPORTED)
      .mockResolvedValueOnce(TEST_DESIGN_SYSTEM_FONTS);
    const getCatalog = vi.fn<DesignSystemApi['getCatalog']>().mockResolvedValue(
      makeDesignSystemCatalogResponse({
        themes: TEST_DESIGN_SYSTEM_THEMES,
        fonts: TEST_DESIGN_SYSTEM_FONTS,
      }),
    );
    const api = makeDesignSystemApi({ listFonts, getCatalog });
    renderPage({ api });
    const table = await waitForFonts(api);
    const deleteTrigger = within(table).getByRole('button', {
      name: 'Supprimer la police Manrope',
    });

    deleteTrigger.focus();
    fireEvent.click(deleteTrigger);
    let dialog = await screen.findByRole('dialog');
    expect(within(dialog).getByText('Supprimer la police ?')).toBeInTheDocument();
    expect(
      within(dialog).getByText(
        'La police « Manrope » sera définitivement supprimée. Vérifiez qu’aucun thème ne la référence.',
      ),
    ).toBeInTheDocument();
    fireEvent.click(within(dialog).getByRole('button', { name: 'Annuler' }));

    await waitFor(() => {
      expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
    });
    expect(api.deleteFont).not.toHaveBeenCalled();
    await waitFor(() => {
      expect(deleteTrigger).toHaveFocus();
    });

    fireEvent.click(deleteTrigger);
    dialog = await screen.findByRole('dialog');
    fireEvent.click(within(dialog).getByRole('button', { name: 'Supprimer' }));

    await waitFor(() => {
      expect(api.deleteFont).toHaveBeenCalledWith(ACCESS_TOKEN, 'manrope');
    });
    expect(await screen.findByRole('status')).toHaveTextContent(
      'La police « Manrope » a été supprimée.',
    );
    await waitFor(() => {
      expect(listFonts).toHaveBeenCalledTimes(2);
      expect(getCatalog).toHaveBeenCalledTimes(1);
    });
    const updatedTable = screen.getByRole('table', { name: 'Polices du design system' });
    expect(within(updatedTable).queryByText('Manrope')).not.toBeInTheDocument();
    await waitFor(() => {
      expect(isFontKey('manrope')).toBe(false);
    });
    expect(getDesignSystemBootstrap().catalog.fonts.map((font) => font.key)).not.toContain(
      'manrope',
    );
    await waitFor(() => {
      expect(screen.getByRole('heading', { name: 'Polices' })).toHaveFocus();
    });
  });

  it('affiche l’état de suppression en cours et désactive la confirmation', async () => {
    let resolveDelete: () => void = () => undefined;
    const pending = new Promise<void>((resolve) => {
      resolveDelete = resolve;
    });
    const deleteFont = vi.fn<DesignSystemApi['deleteFont']>().mockReturnValue(pending);
    const api = makeDesignSystemApi({
      listFonts: vi.fn<DesignSystemApi['listFonts']>().mockResolvedValue(FONTS_WITH_IMPORTED),
      deleteFont,
    });
    renderPage({ api });
    const table = await waitForFonts(api);

    fireEvent.click(within(table).getByRole('button', { name: 'Supprimer la police Manrope' }));
    const dialog = await screen.findByRole('dialog');
    fireEvent.click(within(dialog).getByRole('button', { name: 'Supprimer' }));

    const submitting = await within(dialog).findByRole('button', {
      name: 'Suppression en cours…',
    });
    expect(submitting).toBeDisabled();
    expect(within(dialog).getByRole('button', { name: 'Annuler' })).toBeDisabled();

    await act(async () => {
      resolveDelete();
      await pending;
    });
    expect(await screen.findByRole('status')).toHaveTextContent(
      'La police « Manrope » a été supprimée.',
    );
  });

  it('présente clairement les erreurs de suppression d’une police par code', async () => {
    const listFonts = vi.fn<DesignSystemApi['listFonts']>().mockResolvedValue(FONTS_WITH_IMPORTED);
    const getCatalog = vi
      .fn<DesignSystemApi['getCatalog']>()
      .mockResolvedValue(makeDesignSystemCatalogResponse());
    const deleteFont = vi
      .fn<DesignSystemApi['deleteFont']>()
      .mockRejectedValueOnce(new DesignSystemApiError(409, 'FONT_IN_USE'))
      .mockRejectedValueOnce(new DesignSystemApiError(409, 'FONT_BUILT_IN'))
      .mockRejectedValueOnce(new DesignSystemApiError(404, 'FONT_NOT_FOUND'))
      .mockRejectedValueOnce(new DesignSystemApiError(403, 'ACCESS_DENIED'))
      .mockRejectedValueOnce(new DesignSystemApiError(401, null))
      .mockRejectedValueOnce(new DesignSystemApiError(500, null));
    const api = makeDesignSystemApi({ listFonts, getCatalog, deleteFont });
    renderPage({ api });
    const table = await waitForFonts(api);

    const expectedMessages = [
      'Cette police est utilisée par au moins un thème et ne peut pas être supprimée.',
      'Une police livrée ne peut pas être supprimée.',
      'Cette police n’existe plus dans le catalogue.',
      'Accès refusé. La gestion des polices est réservée aux administrateurs.',
      'Votre session a expiré. Veuillez vous reconnecter.',
      'Impossible de supprimer la police. Réessayez plus tard.',
    ];
    for (const message of expectedMessages) {
      const button = within(table).getByRole('button', {
        name: 'Supprimer la police Manrope',
      });
      await waitFor(() => {
        expect(button).toBeEnabled();
      });
      fireEvent.click(button);
      const dialog = await screen.findByRole('dialog');
      fireEvent.click(within(dialog).getByRole('button', { name: 'Supprimer' }));
      expect(await screen.findByText(message)).toBeInTheDocument();
      await waitFor(() => {
        expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
      });
    }

    expect(deleteFont).toHaveBeenCalledTimes(6);
    await waitFor(() => {
      expect(listFonts).toHaveBeenCalledTimes(4);
      expect(getCatalog).toHaveBeenCalledTimes(3);
    });
    expect(
      within(screen.getByRole('table', { name: 'Polices du design system' })).getByText('Manrope'),
    ).toBeInTheDocument();
  }, 15000);
});

describe('traductions arabes et accessibilité des polices', () => {
  it('affiche la section des polices, son formulaire et la suppression en arabe RTL', async () => {
    const api = makeDesignSystemApi({
      listFonts: vi.fn<DesignSystemApi['listFonts']>().mockResolvedValue(FONTS_WITH_IMPORTED),
    });
    renderPage({ api, language: 'ar' });
    const table = await screen.findByRole('table', { name: 'خطوط نظام التصميم' });

    expect(document.documentElement.dir).toBe('rtl');
    expect(screen.getByRole('heading', { level: 3, name: 'الخطوط' })).toBeInTheDocument();
    expect(within(table).getByRole('columnheader', { name: 'الخط' })).toBeInTheDocument();
    expect(within(table).getByRole('columnheader', { name: 'الفئة' })).toBeInTheDocument();
    expect(within(table).getAllByText('خط مضمّن')).toHaveLength(6);
    expect(within(table).getByText('خط مستورد')).toBeInTheDocument();
    expect(within(fontRow(table, 'Cairo')).getByText('عربي')).toBeInTheDocument();
    expect(within(fontRow(table, 'Geist')).getByText('لاتيني')).toBeInTheDocument();
    expect(within(fontRow(table, 'Geist Mono')).getByText('أحادي المسافة')).toBeInTheDocument();
    expect(
      within(fontRow(table, 'Manrope')).getByRole('button', { name: 'حذف الخط Manrope' }),
    ).toBeInTheDocument();

    expect(screen.getByLabelText('عنوان الخط')).toBeInTheDocument();
    expect(screen.getByLabelText('مفتاح الخط')).toBeInTheDocument();
    expect(screen.getByLabelText('فئة الخط')).toBeInTheDocument();
    expect(screen.getByLabelText('ملف .woff2 للخط')).toHaveAttribute('type', 'file');
    expect(screen.getByRole('button', { name: 'استيراد الخط' })).toBeInTheDocument();

    fireEvent.click(
      within(fontRow(table, 'Manrope')).getByRole('button', { name: 'حذف الخط Manrope' }),
    );
    const dialog = await screen.findByRole('dialog');
    expect(within(dialog).getByText('حذف الخط؟')).toBeInTheDocument();
    expect(
      within(dialog).getByText('سيُحذف الخط «Manrope» نهائيًا. تأكد من عدم استخدامه في أي مظهر.'),
    ).toBeInTheDocument();
    expect(within(dialog).getByRole('button', { name: 'حذف' })).toBeInTheDocument();
    expect(within(dialog).getByRole('button', { name: 'إلغاء' })).toBeInTheDocument();
  });

  it('affiche les diagnostics de thème en anglais', async () => {
    renderPage({ language: 'en' });
    await screen.findByRole('table', { name: 'Design system themes' });

    fireEvent.change(screen.getByLabelText('Theme label'), {
      target: { value: 'Invalid color' },
    });
    fireEvent.change(screen.getByLabelText('Theme JSON content'), {
      target: {
        value: JSON.stringify({
          schemaVersion: 1,
          light: { brand: { primary: '#zzzzzz' } },
        }),
      },
    });

    const diagnostics = await screen.findByRole('alert');
    expect(within(diagnostics).getByText('Theme diagnostics')).toBeInTheDocument();
    expect(within(diagnostics).getByText('Key: light.brand.primary')).toBeInTheDocument();
    expect(within(diagnostics).getByText('Code: invalid-color')).toBeInTheDocument();
    expect(
      within(diagnostics).getByText('light.brand.primary must use the #RRGGBB format'),
    ).toBeInTheDocument();
    expect(document.documentElement.lang).toBe('en');
    expect(document.documentElement.dir).toBe('ltr');
  }, 15_000);
});
