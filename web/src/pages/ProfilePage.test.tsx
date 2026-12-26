import userEvent from '@testing-library/user-event';
import { fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import type { LoginHistoryApi } from '../api/loginHistory';
import { ProfileApiError, type ProfileApi, type UserProfile } from '../api/profile';
import { LANGUAGE_STORAGE_KEY } from '../i18n/translations';
import { PreferencesProvider } from '../preferences/PreferencesProvider';
import {
  makeLoginHistoryApi,
  makeLoginHistoryEntry,
  makeLoginHistoryPage,
  makeProfile,
  makeProfileApi,
} from '../test/fixtures';
import { ProfilePage } from './ProfilePage';

const ACCESS_TOKEN = 'jeton-test';

interface RenderProfileOptions {
  language?: 'fr' | 'ar';
  profile?: UserProfile;
  profileApi?: ProfileApi;
  loginHistoryApi?: LoginHistoryApi;
  onProfileUpdated?: (profile: UserProfile) => void;
}

function renderProfile({
  language = 'fr',
  profile = makeProfile(),
  profileApi = makeProfileApi(profile),
  loginHistoryApi = makeLoginHistoryApi(),
  onProfileUpdated = vi.fn<(profile: UserProfile) => void>(),
}: RenderProfileOptions = {}) {
  window.localStorage.setItem(LANGUAGE_STORAGE_KEY, language);
  render(
    <PreferencesProvider>
      <ProfilePage
        profile={profile}
        profileApi={profileApi}
        loginHistoryApi={loginHistoryApi}
        accessToken={ACCESS_TOKEN}
        onProfileUpdated={onProfileUpdated}
      />
    </PreferencesProvider>,
  );
  return { profileApi, loginHistoryApi, onProfileUpdated };
}

beforeEach(() => {
  window.localStorage.clear();
  vi.useFakeTimers({ toFake: ['Date'] });
  vi.setSystemTime(new Date('2026-12-21T14:05:00Z'));
});

afterEach(() => {
  vi.useRealTimers();
  vi.restoreAllMocks();
});

describe('ProfilePage en français', () => {
  it('affiche l’identité, l’e-mail, le téléphone et les Profils attribués', async () => {
    renderProfile();

    await screen.findByRole('table', { name: 'Historique de mes connexions' });
    expect(screen.getByRole('heading', { level: 2, name: 'Mon profil' })).toBeInTheDocument();
    const identity = screen.getByRole('region', { name: 'Identité' });
    expect(within(identity).getByText('Nom').nextElementSibling).toHaveTextContent('Dupont');
    expect(within(identity).getByText('Prénom').nextElementSibling).toHaveTextContent('Marie');
    expect(within(identity).getByText('Date de naissance').nextElementSibling).toHaveTextContent(
      '12/05/1990',
    );
    expect(within(identity).getByText('E-mail').nextElementSibling).toHaveTextContent(
      'marie.dupont@example.test',
    );
    expect(within(identity).getByText('Téléphone').nextElementSibling).toHaveTextContent(
      '+33 6 12 34 56 78',
    );
    expect(
      within(identity).getByRole('button', { name: 'Modifier mes informations' }),
    ).toBeInTheDocument();

    const profiles = screen.getByRole('region', { name: 'Profils attribués' });
    const items = within(profiles).getAllByRole('listitem');
    expect(items.map((item) => item.textContent)).toEqual(['Administrateur', 'Élève / Adhérent']);
  });

  it('indique « Non renseigné » lorsque le téléphone est absent', () => {
    renderProfile({ profile: makeProfile({ phone: null }) });

    const identity = screen.getByRole('region', { name: 'Identité' });
    expect(within(identity).getByText('Téléphone').nextElementSibling).toHaveTextContent(
      'Non renseigné',
    );
  });

  it('présente les formats régionaux français', async () => {
    renderProfile();

    await screen.findByRole('table', { name: 'Historique de mes connexions' });
    const regional = screen.getByRole('region', { name: 'Formats régionaux' });
    expect(within(regional).getByText('Date').nextElementSibling).toHaveTextContent('21/12/2026');
    expect(within(regional).getByText('Heure (24 h)').nextElementSibling).toHaveTextContent(
      '15:05',
    );
    expect(
      within(regional).getByText('Exemple de montant (EUR)').nextElementSibling,
    ).toHaveTextContent('1 234,56 €');
    expect(within(regional).getByText('Fuseau horaire').nextElementSibling).toHaveTextContent(
      'Europe/Paris',
    );
    expect(
      within(regional).getByText(/restent français quelle que soit la langue/i),
    ).toBeInTheDocument();
  });

  it('affiche l’historique de ses propres connexions', async () => {
    const listMyLoginHistory = vi.fn<LoginHistoryApi['listMyLoginHistory']>().mockResolvedValue(
      makeLoginHistoryPage({
        items: [
          makeLoginHistoryEntry({
            id: 'entree-1',
            occurredAt: '2026-12-21T10:15:30.000Z',
            eventType: 'LOGIN_SUCCEEDED',
          }),
        ],
        totalElements: 1,
      }),
    );
    renderProfile({ loginHistoryApi: makeLoginHistoryApi({ listMyLoginHistory }) });

    const history = await screen.findByRole('region', {
      name: 'Historique de mes connexions',
    });
    expect(listMyLoginHistory).toHaveBeenCalledWith(ACCESS_TOKEN, { page: 0, size: 20 });
    const table = within(history).getByRole('table', {
      name: 'Historique de mes connexions',
    });
    expect(within(table).getByText('Connexion réussie')).toBeInTheDocument();
    expect(within(table).getByText('21/12/2026 11:15')).toBeInTheDocument();
  });

  it('ouvre le formulaire d’édition avec nom, prénom, date de naissance et téléphone, garde l’e-mail en lecture seule et annule sans écrire', async () => {
    const user = userEvent.setup();
    const { profileApi, onProfileUpdated } = renderProfile();

    await user.click(screen.getByRole('button', { name: 'Modifier mes informations' }));

    const form = screen.getByRole('form', { name: 'Modifier mon profil' });
    expect(within(form).getByLabelText('Nom')).toHaveValue('Dupont');
    expect(within(form).getByLabelText('Prénom')).toHaveValue('Marie');
    expect(within(form).getByLabelText('Date de naissance')).toHaveValue('1990-05-12');
    expect(within(form).getByLabelText('Téléphone (facultatif)')).toHaveValue('+33 6 12 34 56 78');
    expect(within(form).getByRole('button', { name: 'Enregistrer' })).toBeInTheDocument();
    expect(within(form).getByRole('button', { name: 'Annuler' })).toBeInTheDocument();

    const identity = screen.getByRole('region', { name: 'Identité' });
    expect(within(identity).getByText('L’e-mail n’est pas modifiable ici.')).toBeInTheDocument();
    expect(within(identity).getByText('E-mail').nextElementSibling).toHaveTextContent(
      'marie.dupont@example.test',
    );
    expect(within(identity).queryByLabelText('E-mail')).not.toBeInTheDocument();

    fireEvent.change(within(form).getByLabelText('Nom'), { target: { value: 'Martin' } });
    await user.click(within(form).getByRole('button', { name: 'Annuler' }));

    expect(profileApi.updateMyPerson).not.toHaveBeenCalled();
    expect(onProfileUpdated).not.toHaveBeenCalled();
    expect(screen.queryByRole('form', { name: 'Modifier mon profil' })).not.toBeInTheDocument();
    expect(identity).toHaveTextContent('Dupont');
  });

  it('valide côté client avant envoi avec messages par champ', async () => {
    const user = userEvent.setup();
    const { profileApi } = renderProfile();

    await user.click(screen.getByRole('button', { name: 'Modifier mes informations' }));
    fireEvent.change(screen.getByLabelText('Nom'), { target: { value: '   ' } });
    fireEvent.change(screen.getByLabelText('Prénom'), { target: { value: '' } });
    fireEvent.change(screen.getByLabelText('Téléphone (facultatif)'), {
      target: { value: '0'.repeat(41) },
    });
    await user.click(screen.getByRole('button', { name: 'Enregistrer' }));

    expect(profileApi.updateMyPerson).not.toHaveBeenCalled();
    expect(screen.getByRole('alert')).toHaveTextContent('Le formulaire contient des erreurs.');
    expect(screen.getAllByText('Ce champ est obligatoire.')).toHaveLength(2);
    expect(
      screen.getByText('Ce champ dépasse la longueur maximale autorisée.'),
    ).toBeInTheDocument();
    for (const label of ['Nom', 'Prénom']) {
      const input = screen.getByLabelText(label);
      expect(input).toHaveAttribute('aria-invalid', 'true');
      expect(
        document.getElementById(input.getAttribute('aria-describedby') ?? ''),
      ).toHaveTextContent('Ce champ est obligatoire.');
    }
    const phone = screen.getByLabelText('Téléphone (facultatif)');
    expect(phone).toHaveAttribute('aria-invalid', 'true');
    expect(document.getElementById(phone.getAttribute('aria-describedby') ?? '')).toHaveTextContent(
      'Ce champ dépasse la longueur maximale autorisée.',
    );
  });

  it('valide la date de naissance côté client avant envoi', async () => {
    const user = userEvent.setup();
    const { profileApi } = renderProfile();

    await user.click(screen.getByRole('button', { name: 'Modifier mes informations' }));
    fireEvent.change(screen.getByLabelText('Date de naissance'), {
      target: { value: '2026-12-23' },
    });
    await user.click(screen.getByRole('button', { name: 'Enregistrer' }));

    expect(profileApi.updateMyPerson).not.toHaveBeenCalled();
    expect(screen.getByRole('alert')).toHaveTextContent('Le formulaire contient des erreurs.');
    const birthDateInput = screen.getByLabelText('Date de naissance');
    expect(birthDateInput).toHaveAttribute('aria-invalid', 'true');
    expect(birthDateInput).toHaveAccessibleDescription('Date de naissance invalide.');

    fireEvent.change(birthDateInput, { target: { value: '' } });
    await user.click(screen.getByRole('button', { name: 'Enregistrer' }));
    expect(profileApi.updateMyPerson).not.toHaveBeenCalled();
    expect(screen.getByLabelText('Date de naissance')).toHaveAccessibleDescription(
      'Ce champ est obligatoire.',
    );
  });

  it('enregistre le profil via le client et met à jour l’affichage sans rechargement', async () => {
    const user = userEvent.setup();
    const updated = makeProfile({
      lastName: 'Martin',
      firstName: 'Claire',
      birthDate: '1991-06-15',
      phone: null,
    });
    const updateMyPerson = vi.fn<ProfileApi['updateMyPerson']>().mockResolvedValue(updated);
    const onProfileUpdated = vi.fn<(profile: UserProfile) => void>();
    renderProfile({
      profileApi: { getMyProfile: vi.fn(), updateMyPerson },
      onProfileUpdated,
    });

    await user.click(screen.getByRole('button', { name: 'Modifier mes informations' }));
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
      expect(updateMyPerson).toHaveBeenCalledWith(ACCESS_TOKEN, {
        lastName: 'Martin',
        firstName: 'Claire',
        birthDate: '1991-06-15',
        phone: null,
      });
    });
    expect(onProfileUpdated).toHaveBeenCalledWith(updated);
    expect(await screen.findByRole('status')).toHaveTextContent('Profil mis à jour.');
    expect(screen.queryByRole('form', { name: 'Modifier mon profil' })).not.toBeInTheDocument();
    const identity = screen.getByRole('region', { name: 'Identité' });
    expect(within(identity).getByText('Nom').nextElementSibling).toHaveTextContent('Martin');
    expect(within(identity).getByText('Prénom').nextElementSibling).toHaveTextContent('Claire');
    expect(within(identity).getByText('Date de naissance').nextElementSibling).toHaveTextContent(
      '15/06/1991',
    );
    expect(within(identity).getByText('Téléphone').nextElementSibling).toHaveTextContent(
      'Non renseigné',
    );
  });

  it('mappe les erreurs de validation serveur sous les champs concernés', async () => {
    const user = userEvent.setup();
    const updateMyPerson = vi.fn<ProfileApi['updateMyPerson']>().mockRejectedValue(
      new ProfileApiError(400, 'HTTP 400', 'VALIDATION_ERROR', [
        { field: 'lastName', code: 'REQUIRED' },
        { field: 'birthDate', code: 'INVALID_BIRTH_DATE' },
        { field: 'phone', code: 'TOO_LONG' },
      ]),
    );
    const onProfileUpdated = vi.fn<(profile: UserProfile) => void>();
    renderProfile({
      profileApi: { getMyProfile: vi.fn(), updateMyPerson },
      onProfileUpdated,
    });

    await user.click(screen.getByRole('button', { name: 'Modifier mes informations' }));
    await user.click(screen.getByRole('button', { name: 'Enregistrer' }));

    await waitFor(() => {
      expect(updateMyPerson).toHaveBeenCalledOnce();
    });
    expect(onProfileUpdated).not.toHaveBeenCalled();
    expect(screen.queryByRole('status')).not.toBeInTheDocument();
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
  });

  it('signale une Personne anonymisée (409) sans actualiser le profil', async () => {
    const user = userEvent.setup();
    const updateMyPerson = vi
      .fn<ProfileApi['updateMyPerson']>()
      .mockRejectedValue(new ProfileApiError(409, 'HTTP 409', 'PERSON_ANONYMIZED'));
    const onProfileUpdated = vi.fn<(profile: UserProfile) => void>();
    renderProfile({
      profileApi: { getMyProfile: vi.fn(), updateMyPerson },
      onProfileUpdated,
    });

    await user.click(screen.getByRole('button', { name: 'Modifier mes informations' }));
    await user.click(screen.getByRole('button', { name: 'Enregistrer' }));

    expect(await screen.findByRole('alert')).toHaveTextContent(
      'Cette Personne anonymisée ne peut plus être modifiée.',
    );
    expect(onProfileUpdated).not.toHaveBeenCalled();
    expect(screen.getByRole('form', { name: 'Modifier mon profil' })).toBeInTheDocument();
  });

  it.each([
    [new ProfileApiError(403, 'HTTP 403', 'ACCESS_DENIED'), 'Accès refusé.'],
    [
      new ProfileApiError(404, 'HTTP 404', 'ACCOUNT_NOT_FOUND'),
      'Votre Compte utilisateur est désactivé ou introuvable. Contactez un administrateur.',
    ],
    [new ProfileApiError(401, 'HTTP 401'), 'Votre session a expiré. Veuillez vous reconnecter.'],
    [new ProfileApiError(400, 'HTTP 400', 'INVALID_REQUEST'), 'La requête est invalide.'],
    [new Error('réseau'), 'Impossible de mettre à jour votre profil.'],
  ])('affiche un message localisé pour %o', async (failure, expectedMessage) => {
    const user = userEvent.setup();
    const updateMyPerson = vi.fn<ProfileApi['updateMyPerson']>().mockRejectedValue(failure);
    renderProfile({ profileApi: { getMyProfile: vi.fn(), updateMyPerson } });

    await user.click(screen.getByRole('button', { name: 'Modifier mes informations' }));
    await user.click(screen.getByRole('button', { name: 'Enregistrer' }));

    expect(await screen.findByRole('alert')).toHaveTextContent(expectedMessage);
  });
});

describe('ProfilePage en arabe', () => {
  it('affiche les libellés arabes en RTL tout en gardant les valeurs et formats français', async () => {
    renderProfile({ language: 'ar' });

    await screen.findByRole('table', { name: 'سجل اتصالاتي' });
    const root = document.documentElement;
    expect(root.lang).toBe('ar');
    expect(root.dir).toBe('rtl');
    expect(root.style.getPropertyValue('--font-family-base')).toContain('Noto Sans Arabic');

    expect(screen.getByRole('heading', { level: 2, name: 'ملفي الشخصي' })).toBeInTheDocument();
    const identity = screen.getByRole('region', { name: 'الهوية' });
    expect(within(identity).getByText('اللقب').nextElementSibling).toHaveTextContent('Dupont');
    expect(within(identity).getByText('الاسم الشخصي').nextElementSibling).toHaveTextContent(
      'Marie',
    );
    expect(within(identity).getByText('تاريخ الميلاد').nextElementSibling).toHaveTextContent(
      '12/05/1990',
    );
    expect(within(identity).getByText('البريد الإلكتروني').nextElementSibling).toHaveTextContent(
      'marie.dupont@example.test',
    );
    expect(within(identity).getByText('الهاتف').nextElementSibling).toHaveTextContent(
      '+33 6 12 34 56 78',
    );
    expect(within(identity).getByRole('button', { name: 'تعديل معلوماتي' })).toBeInTheDocument();

    const profiles = screen.getByRole('region', { name: 'الملفات الشخصية الممنوحة' });
    const items = within(profiles).getAllByRole('listitem');
    expect(items.map((item) => item.textContent)).toEqual(['مسؤول', 'تلميذ / منخرط']);

    const regional = screen.getByRole('region', { name: 'التنسيقات الإقليمية' });
    expect(within(regional).getByText('التاريخ').nextElementSibling).toHaveTextContent(
      '21/12/2026',
    );
    expect(within(regional).getByText('الوقت (24 ساعة)').nextElementSibling).toHaveTextContent(
      '15:05',
    );
    expect(within(regional).getByText('مثال مبلغ (EUR)').nextElementSibling).toHaveTextContent(
      '1 234,56 €',
    );
    expect(within(regional).getByText('المنطقة الزمنية').nextElementSibling).toHaveTextContent(
      'Europe/Paris',
    );

    const history = screen.getByRole('region', { name: 'سجل اتصالاتي' });
    const historyTable = within(history).getByRole('table', { name: 'سجل اتصالاتي' });
    expect(within(historyTable).getByRole('columnheader', { name: 'التاريخ' })).toBeInTheDocument();
    expect(within(historyTable).getByText('نجاح تسجيل الدخول')).toBeInTheDocument();
  });

  it('affiche le formulaire d’édition en arabe RTL', async () => {
    const user = userEvent.setup();
    renderProfile({
      language: 'ar',
      profile: makeProfile({ phone: null }),
    });

    const identity = screen.getByRole('region', { name: 'الهوية' });
    expect(within(identity).getByText('الهاتف').nextElementSibling).toHaveTextContent('غير مُدخل');
    await user.click(within(identity).getByRole('button', { name: 'تعديل معلوماتي' }));

    const form = screen.getByRole('form', { name: 'تعديل ملفي الشخصي' });
    expect(within(form).getByLabelText('اللقب')).toHaveValue('Dupont');
    expect(within(form).getByLabelText('الاسم الشخصي')).toHaveValue('Marie');
    expect(within(form).getByLabelText('تاريخ الميلاد')).toHaveValue('1990-05-12');
    expect(within(form).getByLabelText('الهاتف (اختياري)')).toHaveValue('');
    expect(within(form).getByRole('button', { name: 'حفظ' })).toBeInTheDocument();
    expect(within(form).getByRole('button', { name: 'إلغاء' })).toBeInTheDocument();
    expect(
      within(identity).getByText('البريد الإلكتروني غير قابل للتعديل هنا.'),
    ).toBeInTheDocument();
    expect(document.documentElement.dir).toBe('rtl');
  });
});
