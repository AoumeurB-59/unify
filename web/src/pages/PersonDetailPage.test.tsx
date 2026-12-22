import userEvent from '@testing-library/user-event';
import { act, render, screen } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { PersonApiError, type Person, type PersonApi } from '../api/persons';
import { LANGUAGE_STORAGE_KEY } from '../i18n/translations';
import { PreferencesProvider } from '../preferences/PreferencesProvider';
import { TEST_PERSON, makePerson, makePersonApi } from '../test/fixtures';
import { PersonDetailPage } from './PersonDetailPage';

const ACCESS_TOKEN = 'jeton-test';
const PERSON_ID = TEST_PERSON.id;

interface RenderOptions {
  api?: PersonApi;
  language?: 'fr' | 'ar';
  onBack?: () => void;
}

function renderDetail({
  api = makePersonApi(),
  language = 'fr',
  onBack = vi.fn<() => void>(),
}: RenderOptions = {}) {
  window.localStorage.setItem(LANGUAGE_STORAGE_KEY, language);
  render(
    <PreferencesProvider>
      <PersonDetailPage
        personApi={api}
        accessToken={ACCESS_TOKEN}
        personId={PERSON_ID}
        onBack={onBack}
      />
    </PreferencesProvider>,
  );
  return { api, onBack };
}

beforeEach(() => {
  window.localStorage.clear();
});

afterEach(() => {
  vi.restoreAllMocks();
});

describe('PersonDetailPage en français', () => {
  it('affiche un état de chargement puis la fiche détaillée de la Personne', async () => {
    let resolve: (person: Person) => void = () => undefined;
    const pending = new Promise<Person>((done) => {
      resolve = done;
    });
    const getPerson = vi.fn<PersonApi['getPerson']>().mockReturnValue(pending);
    renderDetail({ api: makePersonApi({ getPerson }) });

    expect(
      screen.getByRole('heading', { level: 2, name: 'Fiche de la Personne' }),
    ).toBeInTheDocument();
    expect(screen.getByRole('status')).toHaveTextContent('Chargement de la fiche…');
    expect(getPerson).toHaveBeenCalledWith(ACCESS_TOKEN, PERSON_ID);

    await act(async () => {
      resolve(TEST_PERSON);
      await pending;
    });

    expect(screen.getByText('Nom').nextElementSibling).toHaveTextContent('Dupont');
    expect(screen.getByText('Prénom').nextElementSibling).toHaveTextContent('Marie');
    expect(screen.getByText('Date de naissance').nextElementSibling).toHaveTextContent(
      '12/05/1990',
    );
    expect(screen.getByText('E-mail').nextElementSibling).toHaveTextContent(
      'marie.dupont@example.test',
    );
    expect(screen.getByText('Téléphone').nextElementSibling).toHaveTextContent('+33 6 12 34 56 78');
    expect(screen.getByRole('button', { name: 'Retour à la liste' })).toBeInTheDocument();
  });

  it('indique qu’un téléphone absent n’est pas renseigné et permet le retour à la liste', async () => {
    const user = userEvent.setup();
    const getPerson = vi
      .fn<PersonApi['getPerson']>()
      .mockResolvedValue(makePerson({ phone: null }));
    const onBack = vi.fn<() => void>();
    renderDetail({ api: makePersonApi({ getPerson }), onBack });

    expect(await screen.findByText('Non renseigné')).toBeInTheDocument();
    await user.click(screen.getByRole('button', { name: 'Retour à la liste' }));
    expect(onBack).toHaveBeenCalledOnce();
  });

  it('signale une Personne introuvable sans proposer de nouvel essai', async () => {
    const getPerson = vi
      .fn<PersonApi['getPerson']>()
      .mockRejectedValue(new PersonApiError(404, 'PERSON_NOT_FOUND'));
    renderDetail({ api: makePersonApi({ getPerson }) });

    expect(await screen.findByRole('alert')).toHaveTextContent('Personne introuvable.');
    expect(screen.queryByRole('button', { name: 'Réessayer' })).not.toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Retour à la liste' })).toBeInTheDocument();
  });

  it('signale un identifiant mal formé comme une Personne introuvable', async () => {
    const getPerson = vi
      .fn<PersonApi['getPerson']>()
      .mockRejectedValue(new PersonApiError(400, 'INVALID_REQUEST'));
    renderDetail({ api: makePersonApi({ getPerson }) });

    expect(await screen.findByRole('alert')).toHaveTextContent('Personne introuvable.');
  });

  it('propose de réessayer après une erreur passagère', async () => {
    const user = userEvent.setup();
    const getPerson = vi
      .fn<PersonApi['getPerson']>()
      .mockRejectedValueOnce(new Error('réseau'))
      .mockResolvedValueOnce(TEST_PERSON);
    renderDetail({ api: makePersonApi({ getPerson }) });

    expect(await screen.findByRole('alert')).toHaveTextContent(
      'Impossible de charger la fiche de la Personne.',
    );
    await user.click(screen.getByRole('button', { name: 'Réessayer' }));

    expect(await screen.findByText('Dupont')).toBeInTheDocument();
    expect(getPerson).toHaveBeenCalledTimes(2);
  });

  it('affiche un accès refusé sur une réponse 403', async () => {
    const getPerson = vi
      .fn<PersonApi['getPerson']>()
      .mockRejectedValue(new PersonApiError(403, 'ACCESS_DENIED'));
    renderDetail({ api: makePersonApi({ getPerson }) });

    expect(await screen.findByRole('alert')).toHaveTextContent(
      'Accès refusé. Cette section est réservée aux administrateurs.',
    );
    expect(screen.queryByRole('button', { name: 'Réessayer' })).not.toBeInTheDocument();
  });

  it('signale une session expirée sur une réponse 401', async () => {
    const getPerson = vi
      .fn<PersonApi['getPerson']>()
      .mockRejectedValue(new PersonApiError(401, null));
    renderDetail({ api: makePersonApi({ getPerson }) });

    expect(await screen.findByRole('alert')).toHaveTextContent(
      'Votre session a expiré. Veuillez vous reconnecter.',
    );
  });
});

describe('PersonDetailPage en arabe', () => {
  it('affiche les libellés arabes en RTL et conserve les valeurs et formats français', async () => {
    const getPerson = vi
      .fn<PersonApi['getPerson']>()
      .mockResolvedValue(makePerson({ phone: null }));
    renderDetail({ api: makePersonApi({ getPerson }), language: 'ar' });

    expect(document.documentElement.lang).toBe('ar');
    expect(document.documentElement.dir).toBe('rtl');
    expect(document.documentElement.style.getPropertyValue('--font-family-base')).toContain(
      'Noto Sans Arabic',
    );

    expect(screen.getByRole('heading', { level: 2, name: 'بطاقة الشخص' })).toBeInTheDocument();
    expect(await screen.findByText('اللقب')).toBeInTheDocument();
    expect(screen.getByText('اللقب').nextElementSibling).toHaveTextContent('Dupont');
    expect(screen.getByText('الاسم الشخصي').nextElementSibling).toHaveTextContent('Marie');
    expect(screen.getByText('تاريخ الميلاد').nextElementSibling).toHaveTextContent('12/05/1990');
    expect(screen.getByText('البريد الإلكتروني').nextElementSibling).toHaveTextContent(
      'marie.dupont@example.test',
    );
    expect(screen.getByText('الهاتف').nextElementSibling).toHaveTextContent('غير مُدخل');
    expect(screen.getByRole('button', { name: 'العودة إلى القائمة' })).toBeInTheDocument();
  });
});
