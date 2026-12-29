import userEvent from '@testing-library/user-event';
import { fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import type { LoginHistoryApi } from '../api/loginHistory';
import { ProfileApiError, type ProfileApi, type UserProfile } from '../api/profile';
import { LANGUAGE_STORAGE_KEY } from '../i18n/translations';
import type { Language } from '../i18n/translations';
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
  language?: Language;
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
      profileApi: { ...makeProfileApi(), updateMyPerson },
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
      profileApi: { ...makeProfileApi(), updateMyPerson },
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
      profileApi: { ...makeProfileApi(), updateMyPerson },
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
    renderProfile({ profileApi: { ...makeProfileApi(), updateMyPerson } });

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

describe('ProfilePage — changement d’e-mail', () => {
  const PENDING: UserProfile = makeProfile({
    pendingEmail: 'nouvelle@example.test',
    pendingEmailExpiresAt: '2026-12-23T10:30:00Z',
  });

  it('affiche l’adresse actuelle et l’état en attente avec échéance et actions', () => {
    renderProfile({ profile: PENDING });

    const section = screen.getByRole('region', { name: 'Adresse e-mail' });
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
    expect(within(section).getByRole('button', { name: 'Modifier l’e-mail' })).toBeInTheDocument();
    expect(within(section).getByRole('button', { name: 'Renvoyer l’e-mail' })).toBeInTheDocument();
    expect(within(section).getByRole('button', { name: 'Annuler la demande' })).toBeInTheDocument();
  });

  it('n’affiche pas d’état en attente quand aucune demande n’existe', () => {
    renderProfile();

    const section = screen.getByRole('region', { name: 'Adresse e-mail' });
    expect(within(section).queryByText('En attente de vérification')).not.toBeInTheDocument();
    expect(
      within(section).queryByRole('button', { name: 'Renvoyer l’e-mail' }),
    ).not.toBeInTheDocument();
    expect(within(section).getByText('Adresse actuelle').nextElementSibling).toHaveTextContent(
      'marie.dupont@example.test',
    );
  });

  it('ouvre le formulaire dédié, valide côté client et annule sans écrire', async () => {
    const user = userEvent.setup();
    const requestEmailChange = vi.fn<ProfileApi['requestEmailChange']>();
    renderProfile({ profileApi: { ...makeProfileApi(), requestEmailChange } });

    await user.click(screen.getByRole('button', { name: 'Modifier l’e-mail' }));
    const form = screen.getByRole('form', { name: 'Modifier l’e-mail' });
    expect(within(form).getByLabelText('Nouvelle adresse e-mail')).toHaveValue('');
    expect(within(form).getByRole('button', { name: 'Enregistrer' })).toBeInTheDocument();
    expect(within(form).getByRole('button', { name: 'Annuler' })).toBeInTheDocument();

    await user.click(within(form).getByRole('button', { name: 'Enregistrer' }));
    expect(requestEmailChange).not.toHaveBeenCalled();
    const input = within(form).getByLabelText('Nouvelle adresse e-mail');
    expect(input).toHaveAttribute('aria-invalid', 'true');
    expect(input).toHaveAccessibleDescription('Ce champ est obligatoire.');

    fireEvent.change(input, { target: { value: 'pas-un-email' } });
    await user.click(within(form).getByRole('button', { name: 'Enregistrer' }));
    expect(requestEmailChange).not.toHaveBeenCalled();
    expect(within(form).getByLabelText('Nouvelle adresse e-mail')).toHaveAccessibleDescription(
      'Adresse e-mail invalide.',
    );

    fireEvent.change(input, { target: { value: `${'a'.repeat(310)}@example.test` } });
    await user.click(within(form).getByRole('button', { name: 'Enregistrer' }));
    expect(requestEmailChange).not.toHaveBeenCalled();
    expect(within(form).getByLabelText('Nouvelle adresse e-mail')).toHaveAccessibleDescription(
      'Ce champ dépasse la longueur maximale autorisée.',
    );

    fireEvent.change(input, { target: { value: '  nouvelle@example.test  ' } });
    await user.click(within(form).getByRole('button', { name: 'Annuler' }));
    expect(requestEmailChange).not.toHaveBeenCalled();
    expect(screen.queryByRole('form', { name: 'Modifier l’e-mail' })).not.toBeInTheDocument();
  });

  it('envoie la demande avec la langue d’interface et affiche l’état en attente', async () => {
    const user = userEvent.setup();
    const requestEmailChange = vi.fn<ProfileApi['requestEmailChange']>().mockResolvedValue({
      pendingEmail: 'nouvelle@example.test',
      pendingEmailExpiresAt: '2026-12-23T10:30:00Z',
    });
    const onProfileUpdated = vi.fn<(profile: UserProfile) => void>();
    renderProfile({
      profileApi: { ...makeProfileApi(), requestEmailChange },
      onProfileUpdated,
    });

    await user.click(screen.getByRole('button', { name: 'Modifier l’e-mail' }));
    fireEvent.change(screen.getByLabelText('Nouvelle adresse e-mail'), {
      target: { value: '  Nouvelle@Example.TEST  ' },
    });
    await user.click(screen.getByRole('button', { name: 'Enregistrer' }));

    await waitFor(() => {
      expect(requestEmailChange).toHaveBeenCalledWith(ACCESS_TOKEN, {
        email: 'Nouvelle@Example.TEST',
        language: 'fr',
      });
    });
    expect(
      await screen.findByText(
        'Demande enregistrée : un e-mail de vérification a été envoyé à la nouvelle adresse.',
      ),
    ).toBeInTheDocument();
    expect(screen.queryByRole('form', { name: 'Modifier l’e-mail' })).not.toBeInTheDocument();
    expect(onProfileUpdated).toHaveBeenCalledWith(
      expect.objectContaining({
        pendingEmail: 'nouvelle@example.test',
        pendingEmailExpiresAt: '2026-12-23T10:30:00Z',
      }),
    );
    expect(screen.getByText('En attente de vérification')).toBeInTheDocument();
    expect(screen.getByText('Adresse en attente').nextElementSibling).toHaveTextContent(
      'nouvelle@example.test',
    );
  });

  it('envoie la demande de changement d’e-mail avec la langue anglaise active', async () => {
    const requestEmailChange = vi.fn<ProfileApi['requestEmailChange']>().mockResolvedValue({
      pendingEmail: 'nouvelle@example.test',
      pendingEmailExpiresAt: '2026-12-23T10:30:00Z',
    });
    renderProfile({
      language: 'en',
      profileApi: { ...makeProfileApi(), requestEmailChange },
    });

    await screen.findByRole('table', { name: 'My sign-in history' });
    fireEvent.click(screen.getByRole('button', { name: 'Change email' }));
    fireEvent.change(screen.getByLabelText('New email address'), {
      target: { value: 'nouvelle@example.test' },
    });
    fireEvent.click(screen.getByRole('button', { name: 'Save' }));

    await waitFor(() => {
      expect(requestEmailChange).toHaveBeenCalledWith(ACCESS_TOKEN, {
        email: 'nouvelle@example.test',
        language: 'en',
      });
    });
    expect(
      await screen.findByText('Request saved: a verification email was sent to the new address.'),
    ).toBeInTheDocument();
  }, 15_000);

  it('traite une demande vers l’adresse actuelle comme un no-op annoncé', async () => {
    const user = userEvent.setup();
    const requestEmailChange = vi.fn<ProfileApi['requestEmailChange']>().mockResolvedValue(null);
    const onProfileUpdated = vi.fn<(profile: UserProfile) => void>();
    renderProfile({
      profileApi: { ...makeProfileApi(), requestEmailChange },
      onProfileUpdated,
    });

    await user.click(screen.getByRole('button', { name: 'Modifier l’e-mail' }));
    fireEvent.change(screen.getByLabelText('Nouvelle adresse e-mail'), {
      target: { value: 'marie.dupont@example.test' },
    });
    await user.click(screen.getByRole('button', { name: 'Enregistrer' }));

    expect(
      await screen.findByText(
        'Cette adresse est déjà votre adresse actuelle : aucune demande créée.',
      ),
    ).toBeInTheDocument();
    expect(onProfileUpdated).not.toHaveBeenCalled();
    expect(screen.queryByText('En attente de vérification')).not.toBeInTheDocument();
  });

  it('renvoie l’e-mail en attente en resoumettant la même adresse avec la langue courante', async () => {
    const user = userEvent.setup();
    const requestEmailChange = vi.fn<ProfileApi['requestEmailChange']>().mockResolvedValue({
      pendingEmail: 'nouvelle@example.test',
      pendingEmailExpiresAt: '2026-12-24T10:30:00Z',
    });
    const onProfileUpdated = vi.fn<(profile: UserProfile) => void>();
    renderProfile({
      profile: PENDING,
      language: 'ar',
      profileApi: { ...makeProfileApi(), requestEmailChange },
      onProfileUpdated,
    });

    const section = screen.getByRole('region', { name: 'عنوان البريد الإلكتروني' });
    await user.click(
      within(section).getByRole('button', { name: 'إعادة إرسال البريد الإلكتروني' }),
    );

    await waitFor(() => {
      expect(requestEmailChange).toHaveBeenCalledWith(ACCESS_TOKEN, {
        email: 'nouvelle@example.test',
        language: 'ar',
      });
    });
    expect(
      await screen.findByText('تمت إعادة إرسال بريد التحقق إلى العنوان قيد الانتظار.'),
    ).toBeInTheDocument();
    expect(onProfileUpdated).toHaveBeenCalledWith(
      expect.objectContaining({ pendingEmailExpiresAt: '2026-12-24T10:30:00Z' }),
    );
    expect(document.documentElement.dir).toBe('rtl');
  });

  it('annule la demande en attente et efface l’état affiché', async () => {
    const user = userEvent.setup();
    const cancelEmailChange = vi.fn<ProfileApi['cancelEmailChange']>().mockResolvedValue();
    const onProfileUpdated = vi.fn<(profile: UserProfile) => void>();
    renderProfile({
      profile: PENDING,
      profileApi: { ...makeProfileApi(), cancelEmailChange },
      onProfileUpdated,
    });

    await user.click(screen.getByRole('button', { name: 'Annuler la demande' }));

    await waitFor(() => {
      expect(cancelEmailChange).toHaveBeenCalledWith(ACCESS_TOKEN);
    });
    expect(await screen.findByText('Demande de changement d’e-mail annulée.')).toBeInTheDocument();
    expect(onProfileUpdated).toHaveBeenCalledWith(
      expect.objectContaining({ pendingEmail: null, pendingEmailExpiresAt: null }),
    );
    expect(screen.queryByText('En attente de vérification')).not.toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'Renvoyer l’e-mail' })).not.toBeInTheDocument();
  });

  it('mappe les erreurs serveur par champ et les refus sans fermer le formulaire', async () => {
    const user = userEvent.setup();
    const requestEmailChange = vi
      .fn<ProfileApi['requestEmailChange']>()
      .mockRejectedValueOnce(
        new ProfileApiError(400, 'HTTP 400', 'VALIDATION_ERROR', [
          { field: 'email', code: 'INVALID_EMAIL' },
        ]),
      )
      .mockRejectedValueOnce(new ProfileApiError(409, 'HTTP 409', 'PERSON_EMAIL_ALREADY_EXISTS'))
      .mockRejectedValueOnce(new ProfileApiError(409, 'HTTP 409', 'PERSON_ANONYMIZED'))
      .mockRejectedValueOnce(new ProfileApiError(503, 'HTTP 503', 'IDENTITY_PROVIDER_UNAVAILABLE'));
    renderProfile({ profileApi: { ...makeProfileApi(), requestEmailChange } });

    await user.click(screen.getByRole('button', { name: 'Modifier l’e-mail' }));
    const input = screen.getByLabelText('Nouvelle adresse e-mail');
    fireEvent.change(input, { target: { value: 'nouvelle@example.test' } });
    await user.click(screen.getByRole('button', { name: 'Enregistrer' }));

    expect(await screen.findByText('Adresse e-mail invalide.')).toBeInTheDocument();
    expect(input).toHaveAttribute('aria-invalid', 'true');

    await user.click(screen.getByRole('button', { name: 'Enregistrer' }));
    expect(
      await screen.findByText('Une Personne avec cet e-mail existe déjà.'),
    ).toBeInTheDocument();
    expect(screen.getByRole('form', { name: 'Modifier l’e-mail' })).toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: 'Enregistrer' }));
    expect(
      await screen.findByText('Cette Personne anonymisée ne peut plus être modifiée.'),
    ).toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: 'Enregistrer' }));
    expect(
      await screen.findByText(
        'Le fournisseur d’identité est indisponible ; la demande n’a pas pu être traitée.',
      ),
    ).toBeInTheDocument();
    expect(requestEmailChange).toHaveBeenCalledTimes(4);
  });

  it('affiche un message localisé pour un refus de compte ou une erreur réseau', async () => {
    const user = userEvent.setup();
    const requestEmailChange = vi
      .fn<ProfileApi['requestEmailChange']>()
      .mockRejectedValueOnce(new ProfileApiError(403, 'HTTP 403', 'ACCESS_DENIED'))
      .mockRejectedValueOnce(new ProfileApiError(401, 'HTTP 401'))
      .mockRejectedValueOnce(new ProfileApiError(400, 'HTTP 400', 'INVALID_REQUEST'))
      .mockRejectedValueOnce(new Error('réseau'));
    renderProfile({ profileApi: { ...makeProfileApi(), requestEmailChange } });

    await user.click(screen.getByRole('button', { name: 'Modifier l’e-mail' }));
    fireEvent.change(screen.getByLabelText('Nouvelle adresse e-mail'), {
      target: { value: 'nouvelle@example.test' },
    });
    for (const expected of [
      'Accès refusé.',
      'Votre session a expiré. Veuillez vous reconnecter.',
      'La requête est invalide.',
      'Impossible d’enregistrer la demande de changement d’e-mail.',
    ]) {
      await user.click(screen.getByRole('button', { name: 'Enregistrer' }));
      expect(await screen.findByText(expected)).toBeInTheDocument();
    }
  });

  it('signale l’échec d’une annulation ou d’un renvoi', async () => {
    const user = userEvent.setup();
    const cancelEmailChange = vi
      .fn<ProfileApi['cancelEmailChange']>()
      .mockRejectedValue(new ProfileApiError(403, 'HTTP 403', 'ACCESS_DENIED'));
    const requestEmailChange = vi
      .fn<ProfileApi['requestEmailChange']>()
      .mockRejectedValue(new ProfileApiError(503, 'HTTP 503', 'IDENTITY_PROVIDER_UNAVAILABLE'));
    renderProfile({
      profile: PENDING,
      profileApi: { ...makeProfileApi(), requestEmailChange, cancelEmailChange },
    });

    await user.click(screen.getByRole('button', { name: 'Annuler la demande' }));
    expect(await screen.findByText('Accès refusé.')).toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: 'Renvoyer l’e-mail' }));
    expect(
      await screen.findByText(
        'Le fournisseur d’identité est indisponible ; la demande n’a pas pu être traitée.',
      ),
    ).toBeInTheDocument();
  });

  it('affiche les libellés arabes du changement d’e-mail en RTL et transmet la langue', async () => {
    const user = userEvent.setup();
    const requestEmailChange = vi.fn<ProfileApi['requestEmailChange']>().mockResolvedValue({
      pendingEmail: 'nouvelle@example.test',
      pendingEmailExpiresAt: '2026-12-23T10:30:00Z',
    });
    renderProfile({
      language: 'ar',
      profileApi: { ...makeProfileApi(), requestEmailChange },
    });

    const section = screen.getByRole('region', { name: 'عنوان البريد الإلكتروني' });
    expect(within(section).getByText('العنوان الحالي').nextElementSibling).toHaveTextContent(
      'marie.dupont@example.test',
    );
    await user.click(within(section).getByRole('button', { name: 'تعديل البريد الإلكتروني' }));
    const form = screen.getByRole('form', { name: 'تعديل البريد الإلكتروني' });
    fireEvent.change(within(form).getByLabelText('عنوان البريد الإلكتروني الجديد'), {
      target: { value: 'nouvelle@example.test' },
    });
    await user.click(within(form).getByRole('button', { name: 'حفظ' }));

    await waitFor(() => {
      expect(requestEmailChange).toHaveBeenCalledWith(ACCESS_TOKEN, {
        email: 'nouvelle@example.test',
        language: 'ar',
      });
    });
    expect(
      await screen.findByText('تم تسجيل الطلب: أُرسل بريد تحقق إلى العنوان الجديد.'),
    ).toBeInTheDocument();
    const pendingRegion = screen.getByRole('region', { name: 'عنوان البريد الإلكتروني' });
    expect(within(pendingRegion).getByText('قيد انتظار التحقق')).toBeInTheDocument();
    expect(
      within(pendingRegion).getByRole('button', { name: 'إعادة إرسال البريد الإلكتروني' }),
    ).toBeInTheDocument();
    expect(within(pendingRegion).getByRole('button', { name: 'إلغاء الطلب' })).toBeInTheDocument();
    expect(document.documentElement.dir).toBe('rtl');
  });
});

describe('ProfilePage avec métadonnées des Profils', () => {
  it('affiche en anglais les libellés et couleurs des Profils issus de /me', async () => {
    renderProfile({ language: 'en' });

    await screen.findByRole('table', { name: 'My sign-in history' });
    const profiles = screen.getByRole('region', { name: 'Assigned profiles' });
    const admin = within(profiles).getByText('Administrator');
    expect(admin.closest('[data-slot="badge"]')?.className).toContain('text-primary');
    const eleve = within(profiles).getByText('Student / Member');
    expect(eleve.closest('[data-slot="badge"]')?.className).toContain('text-success');
  }, 30_000);
});
