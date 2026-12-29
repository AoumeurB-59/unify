import userEvent from '@testing-library/user-event';
import { act, render, screen, waitFor, within } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { AccountApiError, type UserAccount, type UserAccountApi } from '../api/accounts';
import type { ProfileApi } from '../api/profile';
import { LANGUAGE_STORAGE_KEY } from '../i18n/translations';
import { PreferencesProvider } from '../preferences/PreferencesProvider';
import {
  TEST_PERSON,
  TEST_USER_ACCOUNT,
  makeProfileApi,
  makeUserAccount,
  makeUserAccountApi,
} from '../test/fixtures';
import { PersonAccountSection } from './PersonAccountSection';

const ACCESS_TOKEN = 'jeton-test';
const PERSON_ID = TEST_PERSON.id;

interface RenderOptions {
  api?: UserAccountApi;
  profileApi?: ProfileApi;
  language?: 'fr' | 'ar' | 'en';
}

function renderAccount({
  api = makeUserAccountApi(),
  profileApi = makeProfileApi(),
  language = 'fr',
}: RenderOptions = {}) {
  window.localStorage.setItem(LANGUAGE_STORAGE_KEY, language);
  render(
    <PreferencesProvider>
      <PersonAccountSection
        accountApi={api}
        profileApi={profileApi}
        accessToken={ACCESS_TOKEN}
        personId={PERSON_ID}
      />
    </PreferencesProvider>,
  );
  return { api };
}

function absentError(): AccountApiError {
  return new AccountApiError(404, 'ACCOUNT_NOT_FOUND');
}

beforeEach(() => {
  window.localStorage.clear();
});

afterEach(() => {
  vi.restoreAllMocks();
});

describe('PersonAccountSection en français', () => {
  it('charge le Compte utilisateur puis propose l’invitation avec choix des Profils', async () => {
    const user = userEvent.setup();
    const created = makeUserAccount({
      profiles: ['ADMINISTRATEUR', 'INTERVENANT', 'ELEVE_ADHERENT'],
    });
    const getAccount = vi.fn<UserAccountApi['getAccount']>().mockRejectedValue(absentError());
    const inviteAccount = vi.fn<UserAccountApi['inviteAccount']>().mockResolvedValue(created);
    renderAccount({ api: makeUserAccountApi({ getAccount, inviteAccount }) });

    expect(
      screen.getByRole('heading', { level: 3, name: 'Compte utilisateur' }),
    ).toBeInTheDocument();
    const loading = screen.getByRole('status');
    expect(loading).toHaveTextContent('Chargement du Compte utilisateur…');
    expect(loading).toHaveAttribute('aria-busy', 'true');
    expect(getAccount).toHaveBeenCalledWith(ACCESS_TOKEN, PERSON_ID);

    expect(
      await screen.findByRole('heading', { level: 4, name: 'Inviter un Compte utilisateur' }),
    ).toBeInTheDocument();
    const group = screen.getByRole('group', { name: 'Profils attribués' });
    expect(within(group).getAllByRole('checkbox')).toHaveLength(5);
    const selfService = within(group).getByRole('checkbox', { name: 'Élève / Adhérent' });
    expect(selfService).toBeChecked();
    expect(selfService).toBeDisabled();
    expect(
      within(group).getByText('Attribué automatiquement et non retirable.'),
    ).toBeInTheDocument();
    const admin = within(group).getByRole('checkbox', { name: 'Administrateur' });
    const teacher = within(group).getByRole('checkbox', { name: 'Intervenant' });
    expect(admin).not.toBeChecked();
    expect(teacher).not.toBeChecked();

    await user.click(admin);
    await user.click(teacher);
    await user.click(screen.getByRole('button', { name: 'Envoyer l’invitation' }));

    await waitFor(() => {
      expect(inviteAccount).toHaveBeenCalledWith(ACCESS_TOKEN, PERSON_ID, [
        'ADMINISTRATEUR',
        'INTERVENANT',
        'ELEVE_ADHERENT',
      ]);
    });
    expect(await screen.findByRole('status')).toHaveTextContent('Invitation envoyée.');
    expect(screen.getByText('Invitation en attente')).toBeInTheDocument();
    expect(screen.getByText('Actif')).toBeInTheDocument();
    expect(
      screen.queryByRole('heading', { level: 4, name: 'Inviter un Compte utilisateur' }),
    ).not.toBeInTheDocument();
  }, 15_000);

  it('indique l’envoi en cours pendant l’invitation', async () => {
    const user = userEvent.setup();
    let resolve: (account: UserAccount) => void = () => undefined;
    const pending = new Promise<UserAccount>((done) => {
      resolve = done;
    });
    const getAccount = vi.fn<UserAccountApi['getAccount']>().mockRejectedValue(absentError());
    const inviteAccount = vi.fn<UserAccountApi['inviteAccount']>().mockReturnValue(pending);
    renderAccount({ api: makeUserAccountApi({ getAccount, inviteAccount }) });

    const submit = await screen.findByRole('button', { name: 'Envoyer l’invitation' });
    await user.click(submit);

    expect(screen.getByRole('button', { name: 'Envoi de l’invitation…' })).toBeDisabled();
    await act(async () => {
      resolve(TEST_USER_ACCOUNT);
      await pending;
    });
    expect(await screen.findByText('Invitation en attente')).toBeInTheDocument();
  });

  it('affiche les erreurs métier d’invitation en français', async () => {
    const user = userEvent.setup();
    const getAccount = vi.fn<UserAccountApi['getAccount']>().mockRejectedValue(absentError());
    const inviteAccount = vi
      .fn<UserAccountApi['inviteAccount']>()
      .mockRejectedValue(new AccountApiError(409, 'ACCOUNT_ALREADY_EXISTS_FOR_PERSON'));
    renderAccount({ api: makeUserAccountApi({ getAccount, inviteAccount }) });

    await user.click(await screen.findByRole('button', { name: 'Envoyer l’invitation' }));

    expect(await screen.findByRole('alert')).toHaveTextContent(
      'Un Compte utilisateur existe déjà pour cette Personne.',
    );
    expect(screen.getByRole('button', { name: 'Envoyer l’invitation' })).toBeEnabled();
    expect(screen.getByRole('checkbox', { name: 'Élève / Adhérent' })).toBeChecked();
  });

  it('affiche l’état du Compte utilisateur, son invitation et ses Profils', async () => {
    const user = userEvent.setup();
    const resendInvitation = vi
      .fn<UserAccountApi['resendInvitation']>()
      .mockResolvedValue(TEST_USER_ACCOUNT);
    renderAccount({ api: makeUserAccountApi({ resendInvitation }) });

    expect(await screen.findByText('Actif')).toBeInTheDocument();
    expect(screen.getByText('État du Compte utilisateur').nextElementSibling).toHaveTextContent(
      'Actif',
    );
    expect(screen.getByText('État de l’invitation').nextElementSibling).toHaveTextContent(
      'Invitation en attente',
    );
    expect(screen.getByText('Date de création').nextElementSibling).toHaveTextContent(
      '15/01/2026 10:30',
    );

    const profiles = screen.getByRole('list', { name: 'Profils du Compte utilisateur' });
    const intervenant = within(profiles).getByText('Intervenant');
    expect(intervenant).toBeInTheDocument();
    expect(intervenant.closest('[data-slot="badge"]')?.className).toContain('text-info');
    const eleve = within(profiles).getByText('Élève / Adhérent');
    expect(eleve).toBeInTheDocument();
    expect(eleve.closest('[data-slot="badge"]')?.className).toContain('text-success');
    expect(
      within(profiles).queryByRole('button', { name: 'Retirer le Profil Élève / Adhérent' }),
    ).not.toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: 'Renvoyer l’invitation' }));
    await waitFor(() => {
      expect(resendInvitation).toHaveBeenCalledWith(ACCESS_TOKEN, PERSON_ID);
    });
    expect(await screen.findByRole('status')).toHaveTextContent('Invitation renvoyée.');
  }, 15_000);

  it('n’affiche pas le renvoi d’invitation lorsque l’invitation est acceptée', async () => {
    const accepted = makeUserAccount({ invitationStatus: 'ACCEPTED' });
    renderAccount({
      api: makeUserAccountApi({
        getAccount: vi.fn<UserAccountApi['getAccount']>().mockResolvedValue(accepted),
      }),
    });

    expect(await screen.findByText('Invitation acceptée')).toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'Renvoyer l’invitation' })).not.toBeInTheDocument();
  });

  it('attribue puis retire un Profil avec un retour localisé', async () => {
    const user = userEvent.setup();
    const start = makeUserAccount({ profiles: ['ADMINISTRATEUR', 'ELEVE_ADHERENT'] });
    const afterAssign = makeUserAccount({
      profiles: ['ADMINISTRATEUR', 'INTERVENANT', 'ELEVE_ADHERENT'],
    });
    const afterRemove = makeUserAccount({ profiles: ['ELEVE_ADHERENT'] });
    const assignProfile = vi.fn<UserAccountApi['assignProfile']>().mockResolvedValue(afterAssign);
    const removeProfile = vi.fn<UserAccountApi['removeProfile']>().mockResolvedValue(afterRemove);
    renderAccount({
      api: makeUserAccountApi({
        getAccount: vi.fn<UserAccountApi['getAccount']>().mockResolvedValue(start),
        assignProfile,
        removeProfile,
      }),
    });

    const select = await screen.findByLabelText('Profil à attribuer');
    const options = within(select)
      .getAllByRole('option')
      .map((option) => option.textContent);
    expect(options).toEqual([
      'Personnel administratif',
      'Intervenant',
      'Parent / Responsable légal',
    ]);
    await user.selectOptions(select, 'INTERVENANT');
    await user.click(screen.getByRole('button', { name: 'Attribuer le Profil' }));

    await waitFor(() => {
      expect(assignProfile).toHaveBeenCalledWith(ACCESS_TOKEN, PERSON_ID, 'INTERVENANT');
    });
    expect(await screen.findByRole('status')).toHaveTextContent('Profil « Intervenant » attribué.');

    await user.click(screen.getByRole('button', { name: 'Retirer le Profil Administrateur' }));
    const removeDialog = screen.getByRole('dialog', { name: 'Confirmer le retrait du Profil' });
    expect(removeDialog).toHaveTextContent(
      'Retirer le Profil « Administrateur » de ce Compte utilisateur ?',
    );
    await user.click(screen.getByRole('button', { name: 'Annuler' }));
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
    expect(removeProfile).not.toHaveBeenCalled();

    await user.click(screen.getByRole('button', { name: 'Retirer le Profil Administrateur' }));
    await user.click(screen.getByRole('button', { name: 'Confirmer' }));
    await waitFor(() => {
      expect(removeProfile).toHaveBeenCalledWith(ACCESS_TOKEN, PERSON_ID, 'ADMINISTRATEUR');
    });
    expect(await screen.findByRole('status')).toHaveTextContent(
      'Profil « Administrateur » retiré.',
    );
  }, 15_000);

  it('indique lorsque tous les Profils sont déjà attribués', async () => {
    const allProfiles = makeUserAccount({
      profiles: [
        'ADMINISTRATEUR',
        'PERSONNEL_ADMINISTRATIF',
        'INTERVENANT',
        'ELEVE_ADHERENT',
        'PARENT_RESPONSABLE_LEGAL',
      ],
    });
    renderAccount({
      api: makeUserAccountApi({
        getAccount: vi.fn<UserAccountApi['getAccount']>().mockResolvedValue(allProfiles),
      }),
    });

    expect(await screen.findByText('Tous les Profils sont déjà attribués.')).toBeInTheDocument();
    expect(screen.queryByLabelText('Profil à attribuer')).not.toBeInTheDocument();
  });

  it('désactive puis réactive le Compte utilisateur après confirmation', async () => {
    const user = userEvent.setup();
    const disabled = makeUserAccount({ status: 'DISABLED' });
    const deactivateAccount = vi
      .fn<UserAccountApi['deactivateAccount']>()
      .mockResolvedValue(disabled);
    const reactivateAccount = vi
      .fn<UserAccountApi['reactivateAccount']>()
      .mockResolvedValue(TEST_USER_ACCOUNT);
    renderAccount({ api: makeUserAccountApi({ deactivateAccount, reactivateAccount }) });

    await user.click(
      await screen.findByRole('button', { name: 'Désactiver le Compte utilisateur' }),
    );
    const dialog = screen.getByRole('dialog', { name: 'Confirmer la désactivation' });
    expect(dialog).toHaveTextContent(
      'Désactiver le Compte utilisateur de cette Personne ? L’accès et les sessions actives seront coupés.',
    );
    await user.click(screen.getByRole('button', { name: 'Annuler' }));
    expect(deactivateAccount).not.toHaveBeenCalled();

    await user.click(screen.getByRole('button', { name: 'Désactiver le Compte utilisateur' }));
    await user.click(screen.getByRole('button', { name: 'Confirmer' }));

    await waitFor(() => {
      expect(deactivateAccount).toHaveBeenCalledWith(ACCESS_TOKEN, PERSON_ID);
    });
    expect(await screen.findByRole('status')).toHaveTextContent('Compte utilisateur désactivé.');
    expect(screen.getByText('Désactivé')).toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: 'Réactiver le Compte utilisateur' }));
    await waitFor(() => {
      expect(reactivateAccount).toHaveBeenCalledWith(ACCESS_TOKEN, PERSON_ID);
    });
    expect(await screen.findByRole('status')).toHaveTextContent('Compte utilisateur réactivé.');
    expect(screen.getByText('Actif')).toBeInTheDocument();
  }, 15_000);

  it('révoque les sessions actives puis supprime le Compte utilisateur après confirmation', async () => {
    const user = userEvent.setup();
    const revokeSessions = vi.fn<UserAccountApi['revokeSessions']>().mockResolvedValue(undefined);
    const deleteAccount = vi.fn<UserAccountApi['deleteAccount']>().mockResolvedValue(undefined);
    renderAccount({ api: makeUserAccountApi({ revokeSessions, deleteAccount }) });

    await user.click(await screen.findByRole('button', { name: 'Révoquer les sessions actives' }));
    expect(
      screen.getByRole('dialog', { name: 'Confirmer la révocation des sessions' }),
    ).toBeInTheDocument();
    await user.click(screen.getByRole('button', { name: 'Confirmer' }));
    await waitFor(() => {
      expect(revokeSessions).toHaveBeenCalledWith(ACCESS_TOKEN, PERSON_ID);
    });
    expect(await screen.findByRole('status')).toHaveTextContent('Sessions actives révoquées.');
    expect(screen.getByText('Invitation en attente')).toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: 'Supprimer le Compte utilisateur' }));
    expect(
      screen.getByRole('dialog', { name: 'Confirmer la suppression du Compte utilisateur' }),
    ).toHaveTextContent(
      'Supprimer définitivement ce Compte utilisateur et ses Profils ? L’accès sera définitivement supprimé.',
    );
    await user.click(screen.getByRole('button', { name: 'Confirmer' }));
    await waitFor(() => {
      expect(deleteAccount).toHaveBeenCalledWith(ACCESS_TOKEN, PERSON_ID);
    });
    expect(await screen.findByRole('status')).toHaveTextContent('Compte utilisateur supprimé.');
    expect(
      screen.getByRole('heading', { level: 4, name: 'Inviter un Compte utilisateur' }),
    ).toBeInTheDocument();
  }, 15_000);

  it.each([
    {
      name: 'le renvoi d’une invitation déjà acceptée',
      setup: (api: ReturnType<typeof makeUserAccountApi>) => {
        vi.mocked(api.resendInvitation).mockRejectedValue(
          new AccountApiError(409, 'INVITATION_ALREADY_ACCEPTED'),
        );
      },
      action: async (user: ReturnType<typeof userEvent.setup>) => {
        await user.click(await screen.findByRole('button', { name: 'Renvoyer l’invitation' }));
      },
      message: 'L’invitation a déjà été acceptée.',
    },
    {
      name: 'l’attribution d’un Profil déjà attribué',
      setup: (api: ReturnType<typeof makeUserAccountApi>) => {
        vi.mocked(api.assignProfile).mockRejectedValue(
          new AccountApiError(409, 'PROFILE_ALREADY_ASSIGNED'),
        );
      },
      action: async (user: ReturnType<typeof userEvent.setup>) => {
        await user.click(await screen.findByRole('button', { name: 'Attribuer le Profil' }));
      },
      message: 'Ce Profil est déjà attribué au Compte utilisateur.',
    },
    {
      name: 'le retrait d’un Profil obligatoire',
      setup: (api: ReturnType<typeof makeUserAccountApi>) => {
        vi.mocked(api.removeProfile).mockRejectedValue(
          new AccountApiError(409, 'SELF_SERVICE_PROFILE_REQUIRED'),
        );
      },
      action: async (user: ReturnType<typeof userEvent.setup>) => {
        await user.click(
          await screen.findByRole('button', { name: 'Retirer le Profil Intervenant' }),
        );
        await user.click(screen.getByRole('button', { name: 'Confirmer' }));
      },
      message: 'Le Profil « Élève / Adhérent » ne peut pas être retiré.',
    },
    {
      name: 'la désactivation d’un Compte utilisateur déjà désactivé',
      setup: (api: ReturnType<typeof makeUserAccountApi>) => {
        vi.mocked(api.deactivateAccount).mockRejectedValue(
          new AccountApiError(409, 'ACCOUNT_ALREADY_DISABLED'),
        );
      },
      action: async (user: ReturnType<typeof userEvent.setup>) => {
        await user.click(
          await screen.findByRole('button', { name: 'Désactiver le Compte utilisateur' }),
        );
        await user.click(screen.getByRole('button', { name: 'Confirmer' }));
      },
      message: 'Le Compte utilisateur est déjà désactivé.',
    },
    {
      name: 'la révocation indisponible du fournisseur d’identité',
      setup: (api: ReturnType<typeof makeUserAccountApi>) => {
        vi.mocked(api.revokeSessions).mockRejectedValue(
          new AccountApiError(503, 'IDENTITY_PROVIDER_UNAVAILABLE'),
        );
      },
      action: async (user: ReturnType<typeof userEvent.setup>) => {
        await user.click(
          await screen.findByRole('button', { name: 'Révoquer les sessions actives' }),
        );
        await user.click(screen.getByRole('button', { name: 'Confirmer' }));
      },
      message: 'Le fournisseur d’identité est indisponible ; la demande n’a pas pu être traitée.',
    },
    {
      name: 'la suppression refusée par le fournisseur d’identité',
      setup: (api: ReturnType<typeof makeUserAccountApi>) => {
        vi.mocked(api.deleteAccount).mockRejectedValue(
          new AccountApiError(503, 'IDENTITY_PROVIDER_UNAVAILABLE'),
        );
      },
      action: async (user: ReturnType<typeof userEvent.setup>) => {
        await user.click(
          await screen.findByRole('button', { name: 'Supprimer le Compte utilisateur' }),
        );
        await user.click(screen.getByRole('button', { name: 'Confirmer' }));
      },
      message: 'Le fournisseur d’identité est indisponible ; la demande n’a pas pu être traitée.',
    },
  ])(
    'signale l’échec de $name',
    async ({ setup, action, message }) => {
      const user = userEvent.setup();
      const api = makeUserAccountApi();
      setup(api);
      renderAccount({ api });

      await action(user);

      expect(await screen.findByRole('alert')).toHaveTextContent(message);
      expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
    },
    15_000,
  );

  it('signale un accès refusé sans nouvel essai', async () => {
    const getAccount = vi
      .fn<UserAccountApi['getAccount']>()
      .mockRejectedValue(new AccountApiError(403, 'ACCESS_DENIED'));
    renderAccount({ api: makeUserAccountApi({ getAccount }) });

    expect(await screen.findByRole('alert')).toHaveTextContent(
      'Accès refusé. Cette section est réservée aux administrateurs.',
    );
    expect(screen.queryByRole('button', { name: 'Réessayer' })).not.toBeInTheDocument();
    expect(
      screen.queryByRole('heading', { level: 4, name: 'Inviter un Compte utilisateur' }),
    ).not.toBeInTheDocument();
  });

  it('signale une session expirée au chargement', async () => {
    const getAccount = vi
      .fn<UserAccountApi['getAccount']>()
      .mockRejectedValue(new AccountApiError(401, null));
    renderAccount({ api: makeUserAccountApi({ getAccount }) });

    expect(await screen.findByRole('alert')).toHaveTextContent(
      'Votre session a expiré. Veuillez vous reconnecter.',
    );
    expect(screen.queryByRole('button', { name: 'Réessayer' })).not.toBeInTheDocument();
  });

  it('propose de réessayer après une erreur passagère de chargement', async () => {
    const user = userEvent.setup();
    const getAccount = vi
      .fn<UserAccountApi['getAccount']>()
      .mockRejectedValueOnce(new Error('réseau'))
      .mockResolvedValueOnce(TEST_USER_ACCOUNT);
    renderAccount({ api: makeUserAccountApi({ getAccount }) });

    expect(await screen.findByRole('alert')).toHaveTextContent(
      'Impossible de charger le Compte utilisateur.',
    );
    await user.click(screen.getByRole('button', { name: 'Réessayer' }));

    expect(await screen.findByText('Invitation en attente')).toBeInTheDocument();
    expect(getAccount).toHaveBeenCalledTimes(2);
  });
});

describe('PersonAccountSection avec métadonnées dynamiques', () => {
  it('affiche les libellés et couleurs anglais issus du catalogue de l’API', async () => {
    renderAccount({ language: 'en' });

    const profiles = await screen.findByRole('list', { name: 'User account profiles' });
    const intervenant = within(profiles).getByText('Instructor');
    expect(intervenant).toBeInTheDocument();
    expect(intervenant.closest('[data-slot="badge"]')?.className).toContain('text-info');
    expect(within(profiles).getByText('Student / Member')).toBeInTheDocument();
  }, 15_000);

  it('retombe sur les codes de Profils si le catalogue est indisponible', async () => {
    const profileApi = makeProfileApi();
    vi.mocked(profileApi.listProfiles).mockRejectedValue(new Error('indisponible'));
    renderAccount({ profileApi });

    const profiles = await screen.findByRole('list', { name: 'Profils du Compte utilisateur' });
    expect(within(profiles).getByText('INTERVENANT')).toBeInTheDocument();
    expect(within(profiles).getByText('ELEVE_ADHERENT')).toBeInTheDocument();
    expect(screen.queryByLabelText('Profil à attribuer')).not.toBeInTheDocument();
  }, 15_000);
});

describe('PersonAccountSection en arabe', () => {
  it('affiche l’invitation en arabe RTL et choisit les Profils', async () => {
    const user = userEvent.setup();
    const created = makeUserAccount({
      profiles: ['INTERVENANT', 'ELEVE_ADHERENT'],
    });
    const getAccount = vi.fn<UserAccountApi['getAccount']>().mockRejectedValue(absentError());
    const inviteAccount = vi.fn<UserAccountApi['inviteAccount']>().mockResolvedValue(created);
    renderAccount({ language: 'ar', api: makeUserAccountApi({ getAccount, inviteAccount }) });

    expect(document.documentElement.lang).toBe('ar');
    expect(document.documentElement.dir).toBe('rtl');
    expect(document.documentElement.style.getPropertyValue('--font-family-base')).toContain(
      'Noto Sans Arabic',
    );
    expect(
      await screen.findByRole('heading', { level: 4, name: 'دعوة حساب مستخدم' }),
    ).toBeInTheDocument();
    const group = screen.getByRole('group', { name: 'الملفات الشخصية الممنوحة' });
    const selfService = within(group).getByRole('checkbox', { name: 'تلميذ / منخرط' });
    expect(selfService).toBeChecked();
    expect(selfService).toBeDisabled();
    await user.click(within(group).getByRole('checkbox', { name: 'متدخل' }));
    await user.click(screen.getByRole('button', { name: 'إرسال الدعوة' }));

    await waitFor(() => {
      expect(inviteAccount).toHaveBeenCalledWith(ACCESS_TOKEN, PERSON_ID, [
        'INTERVENANT',
        'ELEVE_ADHERENT',
      ]);
    });
    expect(await screen.findByRole('status')).toHaveTextContent('تم إرسال الدعوة.');
    expect(screen.getByText('نشط')).toBeInTheDocument();
    expect(screen.getByText('الدعوة قيد الانتظار')).toBeInTheDocument();
  }, 15_000);

  it('affiche les libellés arabes des actions et localise les erreurs métier', async () => {
    const user = userEvent.setup();
    const deactivateAccount = vi
      .fn<UserAccountApi['deactivateAccount']>()
      .mockRejectedValue(new AccountApiError(409, 'ACCOUNT_ALREADY_DISABLED'));
    renderAccount({
      language: 'ar',
      api: makeUserAccountApi({ deactivateAccount }),
    });

    expect(
      await screen.findByRole('heading', { level: 3, name: 'حساب المستخدم' }),
    ).toBeInTheDocument();
    expect(await screen.findByText('الدعوة قيد الانتظار')).toBeInTheDocument();
    expect(screen.getByText('تاريخ الإنشاء').nextElementSibling).toHaveTextContent(
      '15/01/2026 10:30',
    );
    expect(screen.getByRole('button', { name: 'إعادة إرسال الدعوة' })).toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: 'سحب الملف الشخصي متدخل' }));
    expect(screen.getByRole('dialog', { name: 'تأكيد سحب الملف الشخصي' })).toHaveTextContent(
      'هل تريد سحب الملف الشخصي «متدخل» من حساب المستخدم هذا؟',
    );
    await user.click(screen.getByRole('button', { name: 'إلغاء' }));
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: 'تعطيل حساب المستخدم' }));
    expect(screen.getByRole('dialog', { name: 'تأكيد التعطيل' })).toHaveTextContent(
      'هل تريد تعطيل حساب المستخدم الخاص بهذا الشخص؟ سيتم قطع الوصول والجلسات النشطة.',
    );
    await user.click(screen.getByRole('button', { name: 'تأكيد' }));

    expect(await screen.findByRole('alert')).toHaveTextContent('حساب المستخدم معطّل بالفعل.');
  }, 15_000);
});
