import { act, fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import {
  DesignSystemApiError,
  type DesignSystemApi,
  type DesignSystemCatalogResponse,
  type DesignSystemTheme,
} from '../api/designSystem';
import {
  getDesignSystemBootstrap,
  resetActiveDesignSystem,
  setDesignSystemCatalog,
} from '../design-system/active';
import { resolveDesignSystemOverride } from '../design-system/resolve';
import { LANGUAGE_STORAGE_KEY } from '../i18n/translations';
import { PreferencesProvider } from '../preferences/PreferencesProvider';
import { catalogTheme, makeCatalog, resolvedTheme } from '../test/designSystemCatalog';
import {
  TEST_DESIGN_SYSTEM_THEMES,
  makeDesignSystemApi,
  makeDesignSystemCatalogResponse,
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
  language?: 'fr' | 'ar';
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

function labelInput(): HTMLElement {
  return screen.getByLabelText('Libellé du thème');
}

function jsonInput(): HTMLElement {
  return screen.getByLabelText('Contenu JSON du thème');
}

async function fillValidForm(label = 'Thème Perso', text = VALID_JSON) {
  const user = userEvent.setup();
  await user.clear(labelInput());
  await user.type(labelInput(), label);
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
    await fillValidForm('Police importée', JSON.stringify(config));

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
    await fillValidForm();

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
    await fillValidForm();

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
    await fillValidForm();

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
    await user.type(labelInput(), 'Mon thème');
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
    await fillValidForm(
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
    await fillValidForm(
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
    await fillValidForm('Cassé', '{pas du json');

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
    const user = userEvent.setup();

    fireEvent.change(jsonInput(), { target: { value: VALID_JSON } });
    fireEvent.click(screen.getByRole('button', { name: 'Importer le thème' }));
    expect(await screen.findByRole('alert')).toHaveTextContent(
      'Le libellé du thème est obligatoire.',
    );
    expect(labelInput()).toHaveAttribute('aria-invalid', 'true');
    expect(api.importTheme).not.toHaveBeenCalled();

    await user.type(labelInput(), 'a'.repeat(101));
    fireEvent.click(screen.getByRole('button', { name: 'Importer le thème' }));
    expect(await screen.findByRole('alert')).toHaveTextContent(
      'Le libellé du thème ne doit pas dépasser 100 caractères.',
    );
    expect(api.importTheme).not.toHaveBeenCalled();

    await user.clear(labelInput());
    await user.type(labelInput(), 'Libellé valide');
    fireEvent.change(jsonInput(), { target: { value: '' } });
    fireEvent.click(screen.getByRole('button', { name: 'Importer le thème' }));
    expect(await screen.findByRole('alert')).toHaveTextContent(
      'Le contenu JSON du thème est obligatoire.',
    );
    expect(api.importTheme).not.toHaveBeenCalled();
  });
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
    await fillValidForm();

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
  it('propose « Définir par défaut » sur chaque thème non défaut et « Supprimer » sur chaque thème importé non défaut', async () => {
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
    expect(within(oceanRow).queryByRole('button', { name: /Supprimer/ })).not.toBeInTheDocument();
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
      .mockRejectedValueOnce(new DesignSystemApiError(409, 'THEME_BUILT_IN'))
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
      'Un thème livré ne peut pas être supprimé.',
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

    expect(deleteTheme).toHaveBeenCalledTimes(6);
    await waitFor(() => {
      expect(api.listThemes).toHaveBeenCalledTimes(4);
      expect(api.getCatalog).toHaveBeenCalledTimes(3);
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
