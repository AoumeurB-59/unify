import userEvent from '@testing-library/user-event';
import { act, fireEvent, render, screen, waitFor } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import type { UserAccountApi } from '../api/accounts';
import { PersonApiError, type Person, type PersonApi } from '../api/persons';
import { LANGUAGE_STORAGE_KEY } from '../i18n/translations';
import { PreferencesProvider } from '../preferences/PreferencesProvider';
import { TEST_PERSON, makePerson, makePersonApi, makeUserAccountApi } from '../test/fixtures';
import { PersonDetailPage } from './PersonDetailPage';

const ACCESS_TOKEN = 'jeton-test';
const PERSON_ID = TEST_PERSON.id;

interface RenderOptions {
  api?: PersonApi;
  accountApi?: UserAccountApi;
  language?: 'fr' | 'ar';
  onBack?: () => void;
}

function renderDetail({
  api = makePersonApi(),
  accountApi = makeUserAccountApi(),
  language = 'fr',
  onBack = vi.fn<() => void>(),
}: RenderOptions = {}) {
  window.localStorage.setItem(LANGUAGE_STORAGE_KEY, language);
  render(
    <PreferencesProvider>
      <PersonDetailPage
        personApi={api}
        accountApi={accountApi}
        accessToken={ACCESS_TOKEN}
        personId={PERSON_ID}
        onBack={onBack}
      />
    </PreferencesProvider>,
  );
  return { api, accountApi, onBack };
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
    const loading = screen.getByRole('status');
    expect(loading).toHaveTextContent('Chargement de la fiche…');
    expect(loading).toHaveAttribute('aria-busy', 'true');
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

  it('affiche la gestion du Compte utilisateur et l’anonymisation RGPD sous le détail', async () => {
    const getAccount = vi.fn<UserAccountApi['getAccount']>();
    getAccount.mockResolvedValue({
      id: '00000000-0000-0000-0000-000000000020',
      personId: PERSON_ID,
      status: 'ACTIVE',
      invitationStatus: 'PENDING',
      profiles: ['INTERVENANT', 'ELEVE_ADHERENT'],
      createdAt: '2026-01-15T09:30:00Z',
    });
    renderDetail({ accountApi: makeUserAccountApi({ getAccount }) });

    expect(
      await screen.findByRole('heading', { level: 3, name: 'Compte utilisateur' }),
    ).toBeInTheDocument();
    expect(
      screen.getByRole('heading', { level: 3, name: 'Anonymisation RGPD' }),
    ).toBeInTheDocument();
    expect(getAccount).toHaveBeenCalledWith(ACCESS_TOKEN, PERSON_ID);
    expect(await screen.findByText('Invitation en attente')).toBeInTheDocument();
  }, 15_000);

  it('anonymise la Personne après confirmation et actualise le détail', async () => {
    const user = userEvent.setup();
    const anonymized = makePerson({
      lastName: 'Anonymisé',
      firstName: 'Anonymisé',
      birthDate: '1900-01-01',
      email: 'anonyme-123@anonyme.invalid',
      phone: null,
    });
    const anonymizePerson = vi.fn<PersonApi['anonymizePerson']>().mockResolvedValue(anonymized);
    renderDetail({ api: makePersonApi({ anonymizePerson }) });

    expect(await screen.findByText('Dupont')).toBeInTheDocument();
    await user.click(screen.getByRole('button', { name: 'Anonymiser la Personne (RGPD)' }));
    expect(
      screen.getByRole('dialog', { name: 'Confirmer l’anonymisation RGPD' }),
    ).toBeInTheDocument();
    await user.click(screen.getByRole('button', { name: 'Confirmer' }));

    await waitFor(() => {
      expect(anonymizePerson).toHaveBeenCalledWith(ACCESS_TOKEN, PERSON_ID);
    });
    expect(await screen.findByRole('status')).toHaveTextContent('Personne anonymisée.');
    expect(screen.getByText('Nom').nextElementSibling).toHaveTextContent('Anonymisé');
    expect(screen.getByText('Prénom').nextElementSibling).toHaveTextContent('Anonymisé');
    expect(screen.getByText('Date de naissance').nextElementSibling).toHaveTextContent(
      '01/01/1900',
    );
    expect(screen.getByText('E-mail').nextElementSibling).toHaveTextContent(
      'anonyme-123@anonyme.invalid',
    );
    expect(screen.getByText('Téléphone').nextElementSibling).toHaveTextContent('Non renseigné');
  }, 15_000);

  it('ouvre le formulaire d’édition avec la date de naissance éditable, garde l’e-mail en lecture seule et annule sans écrire', async () => {
    const user = userEvent.setup();
    const updatePerson = vi.fn<PersonApi['updatePerson']>();
    renderDetail({ api: makePersonApi({ updatePerson }) });

    await user.click(await screen.findByRole('button', { name: 'Modifier la Personne' }));

    expect(screen.getByRole('form', { name: 'Modifier la Personne' })).toBeInTheDocument();
    expect(screen.getByLabelText('Nom')).toHaveValue('Dupont');
    expect(screen.getByLabelText('Prénom')).toHaveValue('Marie');
    expect(screen.getByLabelText('Date de naissance')).toHaveValue('1990-05-12');
    expect(screen.getByLabelText('Téléphone (facultatif)')).toHaveValue('+33 6 12 34 56 78');
    expect(screen.getByText('L’e-mail n’est pas modifiable ici.')).toBeInTheDocument();
    expect(screen.getByText('E-mail').nextElementSibling).toHaveTextContent(
      'marie.dupont@example.test',
    );
    expect(screen.queryByLabelText('E-mail')).not.toBeInTheDocument();

    fireEvent.change(screen.getByLabelText('Nom'), { target: { value: 'Martin' } });
    await user.click(screen.getByRole('button', { name: 'Annuler' }));

    expect(updatePerson).not.toHaveBeenCalled();
    expect(screen.queryByRole('form', { name: 'Modifier la Personne' })).not.toBeInTheDocument();
    expect(screen.getByText('Nom').nextElementSibling).toHaveTextContent('Dupont');
    expect(screen.getByRole('button', { name: 'Modifier la Personne' })).toBeInTheDocument();
  });

  it('valide côté client avant envoi avec des messages par champ', async () => {
    const user = userEvent.setup();
    const updatePerson = vi.fn<PersonApi['updatePerson']>();
    renderDetail({ api: makePersonApi({ updatePerson }) });

    await user.click(await screen.findByRole('button', { name: 'Modifier la Personne' }));
    fireEvent.change(screen.getByLabelText('Nom'), { target: { value: '   ' } });
    fireEvent.change(screen.getByLabelText('Prénom'), { target: { value: '' } });
    fireEvent.change(screen.getByLabelText('Téléphone (facultatif)'), {
      target: { value: '0'.repeat(41) },
    });
    await user.click(screen.getByRole('button', { name: 'Enregistrer' }));

    expect(updatePerson).not.toHaveBeenCalled();
    expect(screen.getByRole('alert')).toHaveTextContent('Le formulaire contient des erreurs.');
    expect(screen.getAllByText('Ce champ est obligatoire.')).toHaveLength(2);
    expect(
      screen.getByText('Ce champ dépasse la longueur maximale autorisée.'),
    ).toBeInTheDocument();
  });

  it('valide la date de naissance côté client avant envoi', async () => {
    const user = userEvent.setup();
    const updatePerson = vi.fn<PersonApi['updatePerson']>();
    renderDetail({ api: makePersonApi({ updatePerson }) });

    await user.click(await screen.findByRole('button', { name: 'Modifier la Personne' }));
    fireEvent.change(screen.getByLabelText('Date de naissance'), {
      target: { value: '2999-01-01' },
    });
    await user.click(screen.getByRole('button', { name: 'Enregistrer' }));

    expect(updatePerson).not.toHaveBeenCalled();
    expect(screen.getByRole('alert')).toHaveTextContent('Le formulaire contient des erreurs.');
    expect(screen.getByLabelText('Date de naissance')).toHaveAttribute('aria-invalid', 'true');
    expect(screen.getByLabelText('Date de naissance')).toHaveAccessibleDescription(
      'Date de naissance invalide.',
    );

    fireEvent.change(screen.getByLabelText('Date de naissance'), { target: { value: '' } });
    await user.click(screen.getByRole('button', { name: 'Enregistrer' }));
    expect(updatePerson).not.toHaveBeenCalled();
    expect(screen.getByLabelText('Date de naissance')).toHaveAccessibleDescription(
      'Ce champ est obligatoire.',
    );
  });

  it('enregistre les champs modifiables, annonce le succès et actualise la fiche', async () => {
    const user = userEvent.setup();
    const updated = makePerson({
      lastName: 'Martin',
      firstName: 'Claire',
      email: 'marie.dupont@example.test',
      birthDate: '1991-06-15',
      phone: null,
    });
    const updatePerson = vi.fn<PersonApi['updatePerson']>().mockResolvedValue(updated);
    renderDetail({ api: makePersonApi({ updatePerson }) });

    await user.click(await screen.findByRole('button', { name: 'Modifier la Personne' }));
    fireEvent.change(screen.getByLabelText('Nom'), { target: { value: '  Martin  ' } });
    fireEvent.change(screen.getByLabelText('Prénom'), { target: { value: ' Claire ' } });
    fireEvent.change(screen.getByLabelText('Date de naissance'), {
      target: { value: '1991-06-15' },
    });
    fireEvent.change(screen.getByLabelText('Téléphone (facultatif)'), {
      target: { value: '   ' },
    });
    await user.click(screen.getByRole('button', { name: 'Enregistrer' }));

    await waitFor(() => {
      expect(updatePerson).toHaveBeenCalledWith(ACCESS_TOKEN, PERSON_ID, {
        lastName: 'Martin',
        firstName: 'Claire',
        birthDate: '1991-06-15',
        phone: null,
      });
    });
    expect(await screen.findByRole('status')).toHaveTextContent('Personne mise à jour.');
    expect(screen.queryByRole('form', { name: 'Modifier la Personne' })).not.toBeInTheDocument();
    expect(screen.getByText('Nom').nextElementSibling).toHaveTextContent('Martin');
    expect(screen.getByText('Prénom').nextElementSibling).toHaveTextContent('Claire');
    expect(screen.getByText('Date de naissance').nextElementSibling).toHaveTextContent(
      '15/06/1991',
    );
    expect(screen.getByText('E-mail').nextElementSibling).toHaveTextContent(
      'marie.dupont@example.test',
    );
    expect(screen.getByText('Téléphone').nextElementSibling).toHaveTextContent('Non renseigné');
  });

  it('mappe les erreurs de validation serveur sous les champs concernés', async () => {
    const user = userEvent.setup();
    const updatePerson = vi.fn<PersonApi['updatePerson']>().mockRejectedValue(
      new PersonApiError(400, 'VALIDATION_ERROR', [
        { field: 'lastName', code: 'REQUIRED' },
        { field: 'birthDate', code: 'INVALID_BIRTH_DATE' },
        { field: 'phone', code: 'TOO_LONG' },
      ]),
    );
    renderDetail({ api: makePersonApi({ updatePerson }) });

    await user.click(await screen.findByRole('button', { name: 'Modifier la Personne' }));
    await user.click(screen.getByRole('button', { name: 'Enregistrer' }));

    await waitFor(() => {
      expect(updatePerson).toHaveBeenCalledOnce();
    });
    expect(screen.getByLabelText('Nom')).toHaveAttribute('aria-invalid', 'true');
    expect(screen.getByLabelText('Nom')).toHaveAccessibleDescription('Ce champ est obligatoire.');
    expect(screen.getByLabelText('Téléphone (facultatif)')).toHaveAttribute('aria-invalid', 'true');
    expect(screen.getByLabelText('Date de naissance')).toHaveAttribute('aria-invalid', 'true');
    expect(screen.getByLabelText('Date de naissance')).toHaveAccessibleDescription(
      'Date de naissance invalide.',
    );
    expect(screen.getByLabelText('Téléphone (facultatif)')).toHaveAccessibleDescription(
      'Ce champ dépasse la longueur maximale autorisée.',
    );
    expect(screen.queryByRole('status')).not.toBeInTheDocument();
  });

  it('signale une Personne anonymisée (409) sans actualiser la fiche', async () => {
    const user = userEvent.setup();
    const updatePerson = vi
      .fn<PersonApi['updatePerson']>()
      .mockRejectedValue(new PersonApiError(409, 'PERSON_ANONYMIZED'));
    renderDetail({ api: makePersonApi({ updatePerson }) });

    await user.click(await screen.findByRole('button', { name: 'Modifier la Personne' }));
    await user.click(screen.getByRole('button', { name: 'Enregistrer' }));

    expect(await screen.findByRole('alert')).toHaveTextContent(
      'Cette Personne anonymisée ne peut plus être modifiée.',
    );
    expect(screen.getByRole('form', { name: 'Modifier la Personne' })).toBeInTheDocument();
    expect(screen.queryByRole('status')).not.toBeInTheDocument();
  });

  it.each([
    [
      new PersonApiError(403, 'ACCESS_DENIED'),
      'Accès refusé. Cette section est réservée aux administrateurs.',
    ],
    [new PersonApiError(404, 'PERSON_NOT_FOUND'), 'Personne introuvable.'],
    [new PersonApiError(401, null), 'Votre session a expiré. Veuillez vous reconnecter.'],
    [new PersonApiError(400, 'INVALID_REQUEST'), 'La requête est invalide.'],
    [new Error('réseau'), 'Impossible de mettre à jour la Personne.'],
  ])('affiche un message localisé pour %o', async (failure, expectedMessage) => {
    const user = userEvent.setup();
    const updatePerson = vi.fn<PersonApi['updatePerson']>().mockRejectedValue(failure);
    renderDetail({ api: makePersonApi({ updatePerson }) });

    await user.click(await screen.findByRole('button', { name: 'Modifier la Personne' }));
    await user.click(screen.getByRole('button', { name: 'Enregistrer' }));

    expect(await screen.findByRole('alert')).toHaveTextContent(expectedMessage);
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

  it('affiche le formulaire d’édition en arabe RTL et gère le succès localisé', async () => {
    const user = userEvent.setup();
    const updated = makePerson({ lastName: 'Martin', firstName: 'Claire', phone: null });
    const updatePerson = vi.fn<PersonApi['updatePerson']>().mockResolvedValue(updated);
    renderDetail({ api: makePersonApi({ updatePerson }), language: 'ar' });

    await user.click(await screen.findByRole('button', { name: 'تعديل الشخص' }));
    expect(screen.getByRole('form', { name: 'تعديل الشخص' })).toBeInTheDocument();
    expect(screen.getByLabelText('اللقب')).toHaveValue('Dupont');
    expect(screen.getByLabelText('الاسم الشخصي')).toHaveValue('Marie');
    expect(screen.getByLabelText('تاريخ الميلاد')).toHaveValue('1990-05-12');
    expect(screen.getByLabelText('الهاتف (اختياري)')).toHaveValue('+33 6 12 34 56 78');
    expect(screen.getByText('البريد الإلكتروني غير قابل للتعديل هنا.')).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'حفظ' })).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'إلغاء' })).toBeInTheDocument();
    expect(document.documentElement.dir).toBe('rtl');

    fireEvent.change(screen.getByLabelText('اللقب'), { target: { value: 'Martin' } });
    fireEvent.change(screen.getByLabelText('الاسم الشخصي'), { target: { value: 'Claire' } });
    fireEvent.change(screen.getByLabelText('الهاتف (اختياري)'), { target: { value: '  ' } });
    await user.click(screen.getByRole('button', { name: 'حفظ' }));

    expect(await screen.findByRole('status')).toHaveTextContent('تم تحديث بيانات الشخص.');
    expect(screen.getByText('اللقب').nextElementSibling).toHaveTextContent('Martin');
    expect(screen.getByText('الهاتف').nextElementSibling).toHaveTextContent('غير مُدخل');
  });

  it('affiche la gestion du Compte utilisateur et l’anonymisation en arabe RTL', async () => {
    const user = userEvent.setup();
    renderDetail({
      accountApi: makeUserAccountApi({
        getAccount: vi.fn<UserAccountApi['getAccount']>().mockRejectedValue(new Error('réseau')),
      }),
      language: 'ar',
    });

    expect(
      await screen.findByRole('heading', { level: 3, name: 'حساب المستخدم' }),
    ).toBeInTheDocument();
    expect(
      screen.getByRole('heading', { level: 3, name: 'إخفاء الهوية وفقًا للائحة GDPR' }),
    ).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'إخفاء هوية الشخص (GDPR)' })).toBeInTheDocument();
    expect(await screen.findByRole('alert')).toHaveTextContent('تعذّر تحميل حساب المستخدم.');
    await user.click(screen.getByRole('button', { name: 'إخفاء هوية الشخص (GDPR)' }));
    expect(screen.getByRole('dialog', { name: 'تأكيد إخفاء الهوية' })).toBeInTheDocument();
  }, 15_000);
});
