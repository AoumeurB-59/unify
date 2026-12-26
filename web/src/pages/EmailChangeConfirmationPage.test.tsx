import { StrictMode } from 'react';
import { act, render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { ProfileApiError, type ProfileApi } from '../api/profile';
import { PreferencesProvider } from '../preferences/PreferencesProvider';
import { makeProfileApi } from '../test/fixtures';
import { EmailChangeConfirmationPage, readConfirmationToken } from './EmailChangeConfirmationPage';

function makeApi(confirm: ProfileApi['confirmEmailChange']): ProfileApi {
  return { ...makeProfileApi(), confirmEmailChange: confirm };
}

function renderPage(profileApi: ProfileApi, onLogin?: () => void) {
  return render(
    <PreferencesProvider>
      <EmailChangeConfirmationPage profileApi={profileApi} onLogin={onLogin} />
    </PreferencesProvider>,
  );
}

beforeEach(() => {
  window.localStorage.clear();
  window.history.replaceState({}, '', '/confirmer-email?token=jeton-de-test');
});

afterEach(() => {
  window.history.replaceState({}, '', '/');
});

describe('readConfirmationToken', () => {
  it('lit le jeton de l’URL et considère un jeton absent ou vide comme manquant', () => {
    expect(readConfirmationToken('?token=abc-123')).toBe('abc-123');
    expect(readConfirmationToken('?token=')).toBeNull();
    expect(readConfirmationToken('?token=%20%20')).toBeNull();
    expect(readConfirmationToken('')).toBeNull();
    expect(readConfirmationToken('?autre=valeur')).toBeNull();
  });
});

describe('EmailChangeConfirmationPage', () => {
  it('affiche le chargement puis le succès, appelle l’API une seule fois et propose la connexion', async () => {
    let resolveConfirm: () => void = () => undefined;
    const confirm = vi.fn<ProfileApi['confirmEmailChange']>(
      () =>
        new Promise<void>((resolve) => {
          resolveConfirm = resolve;
        }),
    );
    const onLogin = vi.fn();

    renderPage(makeApi(confirm), onLogin);

    expect(
      screen.getByRole('status', { name: 'Confirmation de votre nouvelle adresse en cours…' }),
    ).toBeInTheDocument();
    await waitFor(() => {
      expect(confirm).toHaveBeenCalledWith('jeton-de-test');
    });

    await act(async () => {
      resolveConfirm();
      await Promise.resolve();
    });

    expect(await screen.findByRole('status')).toHaveTextContent('Adresse e-mail confirmée');
    expect(screen.getByText('Adresse e-mail confirmée')).toBeInTheDocument();
    expect(
      screen.getByText(
        'Votre adresse e-mail a été mise à jour. Reconnectez-vous avec votre nouvelle adresse.',
      ),
    ).toBeInTheDocument();
    expect(screen.queryByText('jeton-de-test')).not.toBeInTheDocument();

    const user = userEvent.setup();
    await user.click(screen.getByRole('button', { name: 'Se connecter' }));
    expect(onLogin).toHaveBeenCalledOnce();
  });

  it('ne relance pas la confirmation sous StrictMode', async () => {
    const confirm = vi.fn<ProfileApi['confirmEmailChange']>().mockResolvedValue();
    render(
      <StrictMode>
        <PreferencesProvider>
          <EmailChangeConfirmationPage profileApi={makeApi(confirm)} />
        </PreferencesProvider>
      </StrictMode>,
    );

    expect(await screen.findByText('Adresse e-mail confirmée')).toBeInTheDocument();
    expect(confirm).toHaveBeenCalledOnce();
  });

  it('signale un jeton absent sans appeler l’API', () => {
    window.history.replaceState({}, '', '/confirmer-email');
    const confirm = vi.fn<ProfileApi['confirmEmailChange']>().mockResolvedValue();

    renderPage(makeApi(confirm));

    expect(screen.getByRole('alert')).toHaveTextContent('Confirmation impossible');
    expect(screen.getByRole('alert')).toHaveTextContent(
      'Le lien de confirmation est incomplet. Ouvrez le lien reçu par e-mail.',
    );
    expect(confirm).not.toHaveBeenCalled();
  });

  it.each([
    [
      400,
      'INVALID_EMAIL_CHANGE_TOKEN',
      'Ce lien de confirmation est invalide, expiré ou déjà utilisé.',
    ],
    [409, 'PERSON_EMAIL_ALREADY_EXISTS', 'Cette adresse e-mail n’est plus disponible.'],
    [
      503,
      'IDENTITY_PROVIDER_UNAVAILABLE',
      'Le service de confirmation est momentanément indisponible.',
    ],
    [500, null, 'La confirmation n’a pas pu aboutir.'],
  ])('affiche un message localisé pour l’erreur %i %s', async (status, code, expectedText) => {
    const confirm = vi
      .fn<ProfileApi['confirmEmailChange']>()
      .mockRejectedValue(new ProfileApiError(status, 'Message', code));

    renderPage(makeApi(confirm));

    const alert = await screen.findByRole('alert');
    expect(alert).toHaveTextContent('Confirmation impossible');
    expect(alert).toHaveTextContent(expectedText);
    expect(alert).not.toHaveTextContent('@');
  });

  it('signale le service indisponible en cas de panne réseau', async () => {
    const confirm = vi
      .fn<ProfileApi['confirmEmailChange']>()
      .mockRejectedValue(new TypeError('Failed'));

    renderPage(makeApi(confirm));

    expect(await screen.findByRole('alert')).toHaveTextContent(
      'Le service de confirmation est momentanément indisponible.',
    );
  });

  it('affiche les messages en arabe et applique le sens RTL', async () => {
    window.localStorage.setItem('unify.language', 'ar');
    const confirm = vi.fn<ProfileApi['confirmEmailChange']>().mockResolvedValue();

    renderPage(makeApi(confirm), vi.fn());

    expect(await screen.findByText('تم تأكيد عنوان البريد الإلكتروني')).toBeInTheDocument();
    expect(screen.getByText('تأكيد عنوان البريد الإلكتروني')).toBeInTheDocument();
    expect(
      screen.getByText('تم تحديث عنوان بريدك الإلكتروني. أعد تسجيل الدخول باستخدام عنوانك الجديد.'),
    ).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'تسجيل الدخول' })).toBeInTheDocument();
    expect(document.documentElement).toHaveAttribute('lang', 'ar');
    expect(document.documentElement).toHaveAttribute('dir', 'rtl');
  });

  it('affiche l’erreur de lien invalide en arabe RTL', async () => {
    window.localStorage.setItem('unify.language', 'ar');
    const confirm = vi
      .fn<ProfileApi['confirmEmailChange']>()
      .mockRejectedValue(new ProfileApiError(400, 'Message', 'INVALID_EMAIL_CHANGE_TOKEN'));

    renderPage(makeApi(confirm));

    expect(await screen.findByRole('alert')).toHaveTextContent(
      'رابط التأكيد هذا غير صالح أو منتهي الصلاحية أو مستعمل بالفعل.',
    );
    expect(document.documentElement).toHaveAttribute('dir', 'rtl');
  });
});
