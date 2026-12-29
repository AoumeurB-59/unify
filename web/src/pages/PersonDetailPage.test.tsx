import userEvent from '@testing-library/user-event';
import { act, fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { AccountApiError, type UserAccountApi } from '../api/accounts';
import { PersonApiError, type Person, type PersonApi } from '../api/persons';
import type { PermissionMatrixApi } from '../api/permissions';
import type { ProfileApi, ProfileCode } from '../api/profile';
import { LANGUAGE_STORAGE_KEY } from '../i18n/translations';
import type { Language } from '../i18n/translations';
import { PreferencesProvider } from '../preferences/PreferencesProvider';
import {
  TEST_PERSON,
  makePermissionMatrix,
  makePermissionMatrixApi,
  makePerson,
  makePersonApi,
  makeProfileApi,
  makeUserAccountApi,
} from '../test/fixtures';
import { PersonDetailPage } from './PersonDetailPage';

const ACCESS_TOKEN = 'jeton-test';
const PERSON_ID = TEST_PERSON.id;

interface RenderOptions {
  api?: PersonApi;
  accountApi?: UserAccountApi;
  language?: Language;
  onBack?: () => void;
  canUpdate?: boolean;
  permissionApi?: PermissionMatrixApi;
  profileApi?: ProfileApi;
  profiles?: readonly ProfileCode[];
}

function renderDetail({
  api = makePersonApi(),
  accountApi = makeUserAccountApi(),
  language = 'fr',
  onBack = vi.fn<() => void>(),
  canUpdate = true,
  permissionApi,
  profileApi = makeProfileApi(),
  profiles,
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
        canUpdate={canUpdate}
        permissionApi={permissionApi}
        profileApi={profileApi}
        profiles={profiles}
      />
    </PreferencesProvider>,
  );
  return { api, accountApi, onBack };
}

function accountAbsentApi(): UserAccountApi {
  return makeUserAccountApi({
    getAccount: vi
      .fn<UserAccountApi['getAccount']>()
      .mockRejectedValue(new AccountApiError(404, 'ACCOUNT_NOT_FOUND')),
  });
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
    expect(await screen.findByText('Invitation en attente')).toBeInTheDocument();
    expect(getAccount).toHaveBeenCalledWith(ACCESS_TOKEN, PERSON_ID);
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

describe('PersonDetailPage — permission de modification', () => {
  const PERSON_UPDATE = {
    module: 'person',
    feature: 'person',
    action: 'UPDATE' as const,
    removable: true,
  };

  function matrixApi(granted: boolean): PermissionMatrixApi {
    const matrix = makePermissionMatrix();
    return makePermissionMatrixApi({
      getMatrix: vi.fn().mockResolvedValue({
        ...matrix,
        profiles: matrix.profiles.map((profile) => {
          if (profile.profile !== 'ADMINISTRATEUR') {
            return profile;
          }
          const withoutUpdate = profile.effectivePermissions.filter(
            (permission) =>
              !(
                permission.module === 'person' &&
                permission.feature === 'person' &&
                permission.action === 'UPDATE'
              ),
          );
          return {
            ...profile,
            effectivePermissions: granted ? [...withoutUpdate, PERSON_UPDATE] : withoutUpdate,
          };
        }),
      }),
    });
  }

  it('masque les actions de modification sans la Permission person/person/UPDATE', async () => {
    renderDetail({
      permissionApi: matrixApi(false),
      profiles: ['ADMINISTRATEUR', 'ELEVE_ADHERENT'],
    });

    expect(await screen.findByText('Dupont')).toBeInTheDocument();
    await waitFor(() => {
      expect(
        screen.queryByRole('button', { name: 'Modifier la Personne' }),
      ).not.toBeInTheDocument();
    });
    expect(screen.queryByRole('button', { name: 'Modifier l’e-mail' })).not.toBeInTheDocument();
  });

  it('affiche les actions de modification quand la Permission person/person/UPDATE est accordée', async () => {
    renderDetail({
      canUpdate: false,
      permissionApi: matrixApi(true),
      profiles: ['ADMINISTRATEUR', 'ELEVE_ADHERENT'],
    });

    expect(await screen.findByRole('button', { name: 'Modifier la Personne' })).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Modifier l’e-mail' })).toBeInTheDocument();
  });
});

describe('PersonDetailPage — changement d’e-mail', () => {
  const PENDING = makePerson({
    pendingEmail: 'nouvelle@example.test',
    pendingEmailExpiresAt: '2026-12-23T10:30:00Z',
  });

  it('affiche l’adresse actuelle et l’état en attente avec échéance et actions', async () => {
    renderDetail({ api: makePersonApi({ getPerson: vi.fn().mockResolvedValue(PENDING) }) });

    const section = await screen.findByRole('region', { name: 'Adresse e-mail' });
    await within(section).findByRole('button', { name: 'Modifier l’e-mail' });
    expect(within(section).getByText('Adresse actuelle').nextElementSibling).toHaveTextContent(
      'marie.dupont@example.test',
    );
    expect(within(section).getByText('Adresse en attente').nextElementSibling).toHaveTextContent(
      'nouvelle@example.test',
    );
    expect(
      within(section).getByText('Échéance de vérification').nextElementSibling,
    ).toHaveTextContent('23/12/2026 11:30');
    expect(within(section).getByText('En attente de vérification')).toBeInTheDocument();
    expect(within(section).getByRole('button', { name: 'Renvoyer l’e-mail' })).toBeInTheDocument();
    expect(within(section).getByRole('button', { name: 'Annuler la demande' })).toBeInTheDocument();
  });

  it('ouvre le formulaire dédié, valide côté client et annule sans écrire', async () => {
    const user = userEvent.setup();
    const requestPersonEmailChange = vi.fn<PersonApi['requestPersonEmailChange']>();
    renderDetail({ api: makePersonApi({ requestPersonEmailChange }) });

    const section = await screen.findByRole('region', { name: 'Adresse e-mail' });
    await user.click(await within(section).findByRole('button', { name: 'Modifier l’e-mail' }));
    const form = within(section).getByRole('form', { name: 'Modifier l’e-mail' });
    const input = within(form).getByLabelText('Nouvelle adresse e-mail');
    expect(input).toHaveValue('');

    await user.click(within(form).getByRole('button', { name: 'Enregistrer' }));
    expect(requestPersonEmailChange).not.toHaveBeenCalled();
    expect(input).toHaveAttribute('aria-invalid', 'true');
    expect(input).toHaveAccessibleDescription('Ce champ est obligatoire.');

    fireEvent.change(input, { target: { value: 'pas-un-email' } });
    await user.click(within(form).getByRole('button', { name: 'Enregistrer' }));
    expect(requestPersonEmailChange).not.toHaveBeenCalled();
    expect(input).toHaveAccessibleDescription('Adresse e-mail invalide.');

    fireEvent.change(input, { target: { value: 'nouvelle@example.test' } });
    await user.click(within(form).getByRole('button', { name: 'Annuler' }));
    expect(requestPersonEmailChange).not.toHaveBeenCalled();
    expect(
      within(section).queryByRole('form', { name: 'Modifier l’e-mail' }),
    ).not.toBeInTheDocument();
  });

  it('envoie la demande différée avec la langue d’interface et affiche l’état en attente', async () => {
    const user = userEvent.setup();
    const requestPersonEmailChange = vi
      .fn<PersonApi['requestPersonEmailChange']>()
      .mockResolvedValue({
        type: 'pending',
        pending: {
          pendingEmail: 'nouvelle@example.test',
          pendingEmailExpiresAt: '2026-12-23T10:30:00Z',
        },
      });
    renderDetail({ api: makePersonApi({ requestPersonEmailChange }) });

    const section = await screen.findByRole('region', { name: 'Adresse e-mail' });
    await user.click(await within(section).findByRole('button', { name: 'Modifier l’e-mail' }));
    fireEvent.change(screen.getByLabelText('Nouvelle adresse e-mail'), {
      target: { value: '  Nouvelle@Example.TEST  ' },
    });
    await user.click(within(section).getByRole('button', { name: 'Enregistrer' }));

    await waitFor(() => {
      expect(requestPersonEmailChange).toHaveBeenCalledWith(ACCESS_TOKEN, PERSON_ID, {
        email: 'Nouvelle@Example.TEST',
        language: 'fr',
      });
    });
    expect(
      await screen.findByText(
        'Demande enregistrée : un e-mail de vérification a été envoyé à la nouvelle adresse.',
      ),
    ).toBeInTheDocument();
    expect(
      within(section).queryByRole('form', { name: 'Modifier l’e-mail' }),
    ).not.toBeInTheDocument();
    expect(within(section).getByText('En attente de vérification')).toBeInTheDocument();
    expect(within(section).getByText('Adresse en attente').nextElementSibling).toHaveTextContent(
      'nouvelle@example.test',
    );
  });

  it('renvoie puis annule la demande en attente avec des succès annoncés', async () => {
    const user = userEvent.setup();
    const requestPersonEmailChange = vi
      .fn<PersonApi['requestPersonEmailChange']>()
      .mockResolvedValue({
        type: 'pending',
        pending: {
          pendingEmail: 'nouvelle@example.test',
          pendingEmailExpiresAt: '2026-12-24T10:30:00Z',
        },
      });
    const cancelPersonEmailChange = vi
      .fn<PersonApi['cancelPersonEmailChange']>()
      .mockResolvedValue(undefined);
    renderDetail({
      api: makePersonApi({
        getPerson: vi.fn().mockResolvedValue(PENDING),
        requestPersonEmailChange,
        cancelPersonEmailChange,
      }),
    });

    const section = await screen.findByRole('region', { name: 'Adresse e-mail' });
    await user.click(await within(section).findByRole('button', { name: 'Renvoyer l’e-mail' }));
    await waitFor(() => {
      expect(requestPersonEmailChange).toHaveBeenCalledWith(ACCESS_TOKEN, PERSON_ID, {
        email: 'nouvelle@example.test',
        language: 'fr',
      });
    });
    expect(
      await screen.findByText('E-mail de vérification renvoyé à l’adresse en attente.'),
    ).toBeInTheDocument();
    expect(
      within(section).getByText('Échéance de vérification').nextElementSibling,
    ).toHaveTextContent('24/12/2026 11:30');

    await user.click(within(section).getByRole('button', { name: 'Annuler la demande' }));
    await waitFor(() => {
      expect(cancelPersonEmailChange).toHaveBeenCalledWith(ACCESS_TOKEN, PERSON_ID);
    });
    expect(await screen.findByText('Demande de changement d’e-mail annulée.')).toBeInTheDocument();
    expect(within(section).queryByText('En attente de vérification')).not.toBeInTheDocument();
    expect(
      within(section).queryByRole('button', { name: 'Renvoyer l’e-mail' }),
    ).not.toBeInTheDocument();
    expect(within(section).getByText('Adresse actuelle').nextElementSibling).toHaveTextContent(
      'marie.dupont@example.test',
    );
  });

  it('modifie directement l’e-mail d’une Personne sans Compte utilisateur', async () => {
    const user = userEvent.setup();
    const updated = makePerson({ email: 'directe@example.test' });
    const requestPersonEmailChange = vi
      .fn<PersonApi['requestPersonEmailChange']>()
      .mockResolvedValue({ type: 'updated', person: updated });
    renderDetail({
      api: makePersonApi({ requestPersonEmailChange }),
      accountApi: accountAbsentApi(),
    });

    const section = await screen.findByRole('region', { name: 'Adresse e-mail' });
    await user.click(await within(section).findByRole('button', { name: 'Modifier l’e-mail' }));
    fireEvent.change(within(section).getByLabelText('Nouvelle adresse e-mail'), {
      target: { value: ' directe@example.test ' },
    });
    await user.click(within(section).getByRole('button', { name: 'Enregistrer' }));

    await waitFor(() => {
      expect(requestPersonEmailChange).toHaveBeenCalledWith(ACCESS_TOKEN, PERSON_ID, {
        email: 'directe@example.test',
        language: 'fr',
      });
    });
    expect(await screen.findByText('E-mail mis à jour.')).toBeInTheDocument();
    expect(within(section).getByText('Adresse actuelle').nextElementSibling).toHaveTextContent(
      'directe@example.test',
    );
    expect(within(section).queryByText('En attente de vérification')).not.toBeInTheDocument();
    expect(
      within(section).queryByRole('button', { name: 'Renvoyer l’e-mail' }),
    ).not.toBeInTheDocument();
    expect(
      within(section).queryByRole('button', { name: 'Annuler la demande' }),
    ).not.toBeInTheDocument();
  });

  it('traite une modification directe sans changement comme un succès annoncé', async () => {
    const user = userEvent.setup();
    const requestPersonEmailChange = vi
      .fn<PersonApi['requestPersonEmailChange']>()
      .mockResolvedValue({ type: 'updated', person: TEST_PERSON });
    renderDetail({
      api: makePersonApi({ requestPersonEmailChange }),
      accountApi: accountAbsentApi(),
    });

    const section = await screen.findByRole('region', { name: 'Adresse e-mail' });
    await user.click(await within(section).findByRole('button', { name: 'Modifier l’e-mail' }));
    fireEvent.change(within(section).getByLabelText('Nouvelle adresse e-mail'), {
      target: { value: 'marie.dupont@example.test' },
    });
    await user.click(within(section).getByRole('button', { name: 'Enregistrer' }));

    expect(
      await screen.findByText('Cette adresse est déjà l’adresse actuelle : aucun changement.'),
    ).toBeInTheDocument();
    expect(within(section).getByText('Adresse actuelle').nextElementSibling).toHaveTextContent(
      'marie.dupont@example.test',
    );
  });

  it('mappe les erreurs serveur par champ et les refus sans fermer le formulaire', async () => {
    const user = userEvent.setup();
    const requestPersonEmailChange = vi
      .fn<PersonApi['requestPersonEmailChange']>()
      .mockRejectedValueOnce(
        new PersonApiError(400, 'VALIDATION_ERROR', [{ field: 'email', code: 'INVALID_EMAIL' }]),
      )
      .mockRejectedValueOnce(new PersonApiError(409, 'PERSON_EMAIL_ALREADY_EXISTS'))
      .mockRejectedValueOnce(new PersonApiError(409, 'PERSON_ANONYMIZED'))
      .mockRejectedValueOnce(new PersonApiError(503, 'IDENTITY_PROVIDER_UNAVAILABLE'))
      .mockRejectedValueOnce(new PersonApiError(403, 'ACCESS_DENIED'));
    renderDetail({ api: makePersonApi({ requestPersonEmailChange }) });

    const section = await screen.findByRole('region', { name: 'Adresse e-mail' });
    await user.click(await within(section).findByRole('button', { name: 'Modifier l’e-mail' }));
    const form = within(section).getByRole('form', { name: 'Modifier l’e-mail' });
    const input = within(form).getByLabelText('Nouvelle adresse e-mail');
    const submit = within(form).getByRole('button', { name: 'Enregistrer' });

    fireEvent.change(input, { target: { value: 'nouvelle@example.test' } });
    await user.click(submit);
    expect(await within(section).findByText('Adresse e-mail invalide.')).toBeInTheDocument();

    await user.click(submit);
    expect(
      await within(section).findByText('Une Personne avec cet e-mail existe déjà.'),
    ).toBeInTheDocument();

    await user.click(submit);
    expect(
      await within(section).findByText('Cette Personne anonymisée ne peut plus être modifiée.'),
    ).toBeInTheDocument();

    await user.click(submit);
    expect(
      await within(section).findByText(
        'Le fournisseur d’identité est indisponible ; la demande n’a pas pu être traitée.',
      ),
    ).toBeInTheDocument();

    await user.click(submit);
    expect(
      await within(section).findByText(
        'Accès refusé. Cette section est réservée aux administrateurs.',
      ),
    ).toBeInTheDocument();
    expect(within(section).getByRole('form', { name: 'Modifier l’e-mail' })).toBeInTheDocument();
  });

  it('masque les actions d’édition et d’e-mail sans Permission', async () => {
    renderDetail({
      api: makePersonApi({ getPerson: vi.fn().mockResolvedValue(PENDING) }),
      canUpdate: false,
    });

    expect(await screen.findByText('Dupont')).toBeInTheDocument();
    const section = await screen.findByRole('region', { name: 'Adresse e-mail' });
    expect(within(section).getByText('Adresse actuelle').nextElementSibling).toHaveTextContent(
      'marie.dupont@example.test',
    );
    expect(within(section).getByText('En attente de vérification')).toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'Modifier la Personne' })).not.toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'Modifier l’e-mail' })).not.toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'Renvoyer l’e-mail' })).not.toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'Annuler la demande' })).not.toBeInTheDocument();
  });

  it('affiche les libellés arabes du changement d’e-mail en RTL et transmet la langue', async () => {
    const user = userEvent.setup();
    const requestPersonEmailChange = vi
      .fn<PersonApi['requestPersonEmailChange']>()
      .mockResolvedValue({
        type: 'pending',
        pending: {
          pendingEmail: 'nouvelle@example.test',
          pendingEmailExpiresAt: '2026-12-23T10:30:00Z',
        },
      });
    renderDetail({
      language: 'ar',
      api: makePersonApi({ requestPersonEmailChange }),
    });

    expect(document.documentElement.dir).toBe('rtl');
    const section = await screen.findByRole('region', { name: 'عنوان البريد الإلكتروني' });
    expect(within(section).getByText('العنوان الحالي').nextElementSibling).toHaveTextContent(
      'marie.dupont@example.test',
    );
    await user.click(
      await within(section).findByRole('button', { name: 'تعديل البريد الإلكتروني' }),
    );
    fireEvent.change(within(section).getByLabelText('عنوان البريد الإلكتروني الجديد'), {
      target: { value: 'nouvelle@example.test' },
    });
    await user.click(within(section).getByRole('button', { name: 'حفظ' }));

    await waitFor(() => {
      expect(requestPersonEmailChange).toHaveBeenCalledWith(ACCESS_TOKEN, PERSON_ID, {
        email: 'nouvelle@example.test',
        language: 'ar',
      });
    });
    expect(
      await screen.findByText('تم تسجيل الطلب: أُرسل بريد تحقق إلى العنوان الجديد.'),
    ).toBeInTheDocument();
    expect(within(section).getByText('قيد انتظار التحقق')).toBeInTheDocument();
    expect(
      within(section).getByRole('button', { name: 'إعادة إرسال البريد الإلكتروني' }),
    ).toBeInTheDocument();
    expect(within(section).getByRole('button', { name: 'إلغاء الطلب' })).toBeInTheDocument();
    expect(document.documentElement.dir).toBe('rtl');
  });

  it('envoie la demande de changement d’e-mail administrateur avec la langue anglaise', async () => {
    const requestPersonEmailChange = vi
      .fn<PersonApi['requestPersonEmailChange']>()
      .mockResolvedValue({
        type: 'pending',
        pending: {
          pendingEmail: 'nouvelle@example.test',
          pendingEmailExpiresAt: '2026-12-23T10:30:00Z',
        },
      });
    renderDetail({
      language: 'en',
      api: makePersonApi({ requestPersonEmailChange }),
    });

    expect(document.documentElement.dir).toBe('ltr');
    const section = await screen.findByRole('region', { name: 'Email address' });
    fireEvent.click(await within(section).findByRole('button', { name: 'Change email' }));
    fireEvent.change(within(section).getByLabelText('New email address'), {
      target: { value: 'nouvelle@example.test' },
    });
    fireEvent.click(within(section).getByRole('button', { name: 'Save' }));

    await waitFor(() => {
      expect(requestPersonEmailChange).toHaveBeenCalledWith(ACCESS_TOKEN, PERSON_ID, {
        email: 'nouvelle@example.test',
        language: 'en',
      });
    });
    expect(
      await screen.findByText('Request saved: a verification email was sent to the new address.'),
    ).toBeInTheDocument();
  }, 15_000);
});
