import userEvent from '@testing-library/user-event';
import { act, fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { PersonApiError, type PersonApi, type PersonPage } from '../api/persons';
import { LANGUAGE_STORAGE_KEY } from '../i18n/translations';
import { PreferencesProvider } from '../preferences/PreferencesProvider';
import { TEST_PERSON, makePerson, makePersonApi, makePersonPage } from '../test/fixtures';
import { PersonsPage } from './PersonsPage';

const ACCESS_TOKEN = 'jeton-test';

interface RenderOptions {
  api?: PersonApi;
  language?: 'fr' | 'ar';
  onOpenPerson?: (id: string) => void;
  onCreatePerson?: () => void;
}

function renderPersons({
  api = makePersonApi(),
  language = 'fr',
  onOpenPerson = vi.fn<(id: string) => void>(),
  onCreatePerson = vi.fn<() => void>(),
}: RenderOptions = {}) {
  window.localStorage.setItem(LANGUAGE_STORAGE_KEY, language);
  render(
    <PreferencesProvider>
      <PersonsPage
        personApi={api}
        accessToken={ACCESS_TOKEN}
        onOpenPerson={onOpenPerson}
        onCreatePerson={onCreatePerson}
      />
    </PreferencesProvider>,
  );
  return { api, onOpenPerson, onCreatePerson };
}

beforeEach(() => {
  window.localStorage.clear();
});

afterEach(() => {
  vi.restoreAllMocks();
});

describe('PersonsPage en français', () => {
  it('affiche un état de chargement puis la liste paginée des Personnes', async () => {
    let resolve: (page: PersonPage) => void = () => undefined;
    const pending = new Promise<PersonPage>((done) => {
      resolve = done;
    });
    const listPersons = vi.fn<PersonApi['listPersons']>().mockReturnValue(pending);
    renderPersons({ api: makePersonApi({ listPersons }) });

    expect(screen.getByRole('heading', { level: 2, name: 'Personnes' })).toBeInTheDocument();
    const loading = screen.getByRole('status');
    expect(loading).toHaveTextContent('Chargement des Personnes…');
    expect(loading).toHaveAttribute('aria-busy', 'true');
    expect(loading).toHaveAttribute('aria-live', 'polite');
    expect(listPersons).toHaveBeenCalledWith(ACCESS_TOKEN, { page: 0, size: 20 });

    const martin = makePerson({
      id: '00000000-0000-0000-0000-000000000011',
      lastName: 'Martin',
      firstName: 'Paul',
      birthDate: '1985-01-02',
      email: 'paul.martin@example.test',
      phone: null,
    });
    await act(async () => {
      resolve(makePersonPage({ items: [TEST_PERSON, martin], totalElements: 2 }));
      await pending;
    });

    const table = screen.getByRole('table', { name: 'Liste des Personnes' });
    for (const header of ['Nom', 'Prénom', 'Date de naissance', 'E-mail', 'Téléphone', 'Actions']) {
      expect(within(table).getByRole('columnheader', { name: header })).toBeInTheDocument();
    }
    expect(within(table).getByText('Dupont')).toBeInTheDocument();
    expect(within(table).getByText('Marie')).toBeInTheDocument();
    expect(within(table).getByText('12/05/1990')).toBeInTheDocument();
    expect(within(table).getByText('marie.dupont@example.test')).toBeInTheDocument();
    expect(within(table).getByText('+33 6 12 34 56 78')).toBeInTheDocument();
    expect(within(table).getByText('Martin')).toBeInTheDocument();
    expect(within(table).getByText('02/01/1985')).toBeInTheDocument();
    expect(within(table).getByText('Non renseigné')).toBeInTheDocument();
    expect(
      within(table).getByRole('button', { name: 'Voir la fiche de Marie Dupont' }),
    ).toBeInTheDocument();
    expect(
      within(table).getByRole('button', { name: 'Voir la fiche de Paul Martin' }),
    ).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Créer une Personne' })).toBeInTheDocument();
  });

  it('recherche par nom, prénom ou e-mail et revient à la première page', async () => {
    const user = userEvent.setup();
    const listPersons = vi.fn<PersonApi['listPersons']>().mockImplementation((_, params) => {
      if (params?.page === 1) {
        return Promise.resolve(
          makePersonPage({
            items: [makePerson({ lastName: 'Martin', firstName: 'Paul' })],
            page: 1,
            totalElements: 2,
            totalPages: 2,
          }),
        );
      }
      if (params?.search === 'bonjour@example.test') {
        return Promise.resolve(
          makePersonPage({
            items: [makePerson({ id: 'id-3', lastName: 'Bonjour', email: 'bonjour@example.test' })],
            totalElements: 1,
            totalPages: 1,
          }),
        );
      }
      return Promise.resolve(
        makePersonPage({
          items: [TEST_PERSON, makePerson({ id: 'id-2', lastName: 'Martin' })],
          totalElements: 2,
          totalPages: 2,
        }),
      );
    });
    renderPersons({ api: makePersonApi({ listPersons }) });
    await screen.findByText('Dupont');

    await user.click(screen.getByRole('button', { name: 'Page suivante' }));
    expect(await screen.findByText('Martin')).toBeInTheDocument();
    expect(listPersons).toHaveBeenLastCalledWith(ACCESS_TOKEN, { page: 1, size: 20 });

    const searchInput = screen.getByLabelText('Rechercher une personne');
    await user.type(searchInput, '  bonjour@example.test  ');
    await user.click(screen.getByRole('button', { name: 'Rechercher' }));

    await screen.findByText('Bonjour');
    expect(listPersons).toHaveBeenLastCalledWith(ACCESS_TOKEN, {
      page: 0,
      size: 20,
      search: 'bonjour@example.test',
    });
    expect(screen.queryByText('Dupont')).not.toBeInTheDocument();
  });

  it('soumet la recherche avec la touche Entrée', async () => {
    const user = userEvent.setup();
    const listPersons = vi.fn<PersonApi['listPersons']>().mockResolvedValue(makePersonPage());
    renderPersons({ api: makePersonApi({ listPersons }) });
    await screen.findByText('Dupont');

    await user.type(screen.getByLabelText('Rechercher une personne'), 'dupont{Enter}');

    await waitFor(() => {
      expect(listPersons).toHaveBeenLastCalledWith(ACCESS_TOKEN, {
        page: 0,
        size: 20,
        search: 'dupont',
      });
    });
  });

  it('pagine la liste avec les boutons précédent et suivant', async () => {
    const user = userEvent.setup();
    const listPersons = vi.fn<PersonApi['listPersons']>().mockImplementation((_, params) => {
      if (params?.page === 1) {
        return Promise.resolve(
          makePersonPage({
            items: [makePerson({ id: 'id-2', lastName: 'Martin' })],
            page: 1,
            totalElements: 2,
            totalPages: 2,
          }),
        );
      }
      return Promise.resolve(
        makePersonPage({
          items: [TEST_PERSON],
          page: 0,
          totalElements: 2,
          totalPages: 2,
        }),
      );
    });
    renderPersons({ api: makePersonApi({ listPersons }) });
    await screen.findByText('Dupont');

    expect(screen.getByText('Page 1 sur 2 — 2 Personnes')).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Page précédente' })).toBeDisabled();
    const next = screen.getByRole('button', { name: 'Page suivante' });
    expect(next).toBeEnabled();

    await user.click(next);

    expect(await screen.findByText('Martin')).toBeInTheDocument();
    expect(listPersons).toHaveBeenLastCalledWith(ACCESS_TOKEN, { page: 1, size: 20 });
    expect(screen.getByText('Page 2 sur 2 — 2 Personnes')).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Page suivante' })).toBeDisabled();
    const previous = screen.getByRole('button', { name: 'Page précédente' });
    expect(previous).toBeEnabled();

    await user.click(previous);

    expect(await screen.findByText('Dupont')).toBeInTheDocument();
    expect(listPersons).toHaveBeenLastCalledWith(ACCESS_TOKEN, { page: 0, size: 20 });
  });

  it('ouvre la fiche détaillée et lance la création', async () => {
    const user = userEvent.setup();
    const onOpenPerson = vi.fn<(id: string) => void>();
    const onCreatePerson = vi.fn<() => void>();
    renderPersons({ onOpenPerson, onCreatePerson });
    await screen.findByText('Dupont');

    await user.click(screen.getByRole('button', { name: 'Voir la fiche de Marie Dupont' }));
    expect(onOpenPerson).toHaveBeenCalledWith(TEST_PERSON.id);

    await user.click(screen.getByRole('button', { name: 'Créer une Personne' }));
    expect(onCreatePerson).toHaveBeenCalledOnce();
  });

  it('signale une liste vide et une recherche sans résultat', async () => {
    const user = userEvent.setup();
    const listPersons = vi
      .fn<PersonApi['listPersons']>()
      .mockResolvedValueOnce(makePersonPage({ items: [], totalElements: 0, totalPages: 0 }))
      .mockResolvedValueOnce(makePersonPage({ items: [], totalElements: 0, totalPages: 0 }));
    renderPersons({ api: makePersonApi({ listPersons }) });

    expect(await screen.findByText('Aucune Personne enregistrée.')).toBeInTheDocument();
    expect(screen.queryByRole('table')).not.toBeInTheDocument();

    await user.type(screen.getByLabelText('Rechercher une personne'), 'inconnu');
    await user.click(screen.getByRole('button', { name: 'Rechercher' }));

    expect(
      await screen.findByText('Aucune Personne ne correspond à votre recherche.'),
    ).toBeInTheDocument();
  });

  it('affiche l’aide de recherche dans une info-bulle', async () => {
    renderPersons();
    await screen.findByRole('table', { name: 'Liste des Personnes' });

    const input = screen.getByLabelText('Rechercher une personne');
    expect(input).toHaveAttribute('placeholder', 'Nom, prénom ou e-mail');
    const help = screen.getByRole('button', { name: 'Aide sur la recherche de Personne' });
    fireEvent.focus(help);

    expect(await screen.findByRole('tooltip')).toHaveTextContent(
      'Rechercher par nom, prénom, e-mail',
    );
  });

  it('propose de réessayer après une erreur passagère', async () => {
    const user = userEvent.setup();
    const listPersons = vi
      .fn<PersonApi['listPersons']>()
      .mockRejectedValueOnce(new Error('réseau'))
      .mockResolvedValueOnce(makePersonPage());
    renderPersons({ api: makePersonApi({ listPersons }) });

    expect(await screen.findByRole('alert')).toHaveTextContent(
      'Impossible de charger les Personnes.',
    );
    await user.click(screen.getByRole('button', { name: 'Réessayer' }));

    expect(await screen.findByText('Dupont')).toBeInTheDocument();
    expect(listPersons).toHaveBeenCalledTimes(2);
  });

  it('affiche un accès refusé sans nouvel essai sur une réponse 403', async () => {
    const listPersons = vi
      .fn<PersonApi['listPersons']>()
      .mockRejectedValue(new PersonApiError(403, 'ACCESS_DENIED'));
    renderPersons({ api: makePersonApi({ listPersons }) });

    expect(await screen.findByRole('alert')).toHaveTextContent(
      'Accès refusé. Cette section est réservée aux administrateurs.',
    );
    expect(screen.queryByRole('button', { name: 'Réessayer' })).not.toBeInTheDocument();
  });
});

describe('PersonsPage en arabe', () => {
  it('affiche les libellés arabes en RTL et conserve les données et formats français', async () => {
    const listPersons = vi.fn<PersonApi['listPersons']>().mockResolvedValue(
      makePersonPage({
        items: [TEST_PERSON],
        page: 0,
        totalElements: 42,
        totalPages: 2,
      }),
    );
    renderPersons({ api: makePersonApi({ listPersons }), language: 'ar' });

    expect(document.documentElement.lang).toBe('ar');
    expect(document.documentElement.dir).toBe('rtl');
    expect(document.documentElement.style.getPropertyValue('--font-family-base')).toContain(
      'Noto Sans Arabic',
    );

    expect(screen.getByRole('heading', { level: 2, name: 'الأشخاص' })).toBeInTheDocument();
    expect(screen.getByLabelText('البحث عن شخص')).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'مساعدة حول البحث عن الشخص' })).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'بحث' })).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'إنشاء شخص' })).toBeInTheDocument();

    const table = await screen.findByRole('table', { name: 'قائمة الأشخاص' });
    expect(within(table).getByRole('columnheader', { name: 'اللقب' })).toBeInTheDocument();
    expect(within(table).getByRole('columnheader', { name: 'الاسم الشخصي' })).toBeInTheDocument();
    expect(within(table).getByRole('columnheader', { name: 'تاريخ الميلاد' })).toBeInTheDocument();
    expect(
      within(table).getByRole('columnheader', { name: 'البريد الإلكتروني' }),
    ).toBeInTheDocument();
    expect(within(table).getByRole('columnheader', { name: 'الهاتف' })).toBeInTheDocument();
    expect(within(table).getByText('Dupont')).toBeInTheDocument();
    expect(within(table).getByText('12/05/1990')).toBeInTheDocument();
    expect(within(table).getByText('marie.dupont@example.test')).toBeInTheDocument();
    expect(
      within(table).getByRole('button', { name: 'عرض بطاقة Marie Dupont' }),
    ).toBeInTheDocument();
    expect(screen.getByText('الصفحة 1 من 2 — 42 أشخاص')).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'الصفحة السابقة' })).toBeDisabled();
    expect(screen.getByRole('button', { name: 'الصفحة التالية' })).toBeEnabled();
  });
});
