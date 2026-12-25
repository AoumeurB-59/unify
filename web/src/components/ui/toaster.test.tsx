import userEvent from '@testing-library/user-event';
import { act, render, screen } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it } from 'vitest';
import { LANGUAGE_STORAGE_KEY } from '@/i18n/translations';
import { PreferencesProvider } from '@/preferences/PreferencesProvider';
import { Button } from './button';
import { Toaster, toast } from './sonner';

function ToastHarness() {
  return (
    <div>
      <Button
        onClick={() => {
          toast.success('Enregistrement réussi.');
        }}
      >
        Succès
      </Button>
      <Button
        onClick={() => {
          toast.error('Échec de l’enregistrement.');
        }}
      >
        Erreur
      </Button>
      <Button
        onClick={() => {
          toast.info('Information utile.');
        }}
      >
        Information
      </Button>
      <Button
        onClick={() => {
          toast.warning('Attention requise.');
        }}
      >
        Avertissement
      </Button>
      <Button
        onClick={() => {
          toast('Message neutre.');
        }}
      >
        Neutre
      </Button>
    </div>
  );
}

function renderToaster() {
  return render(
    <PreferencesProvider>
      <Toaster visibleToasts={10} />
      <ToastHarness />
    </PreferencesProvider>,
  );
}

beforeEach(() => {
  window.localStorage.clear();
  document.documentElement.lang = 'fr';
  document.documentElement.dir = 'ltr';
});

afterEach(() => {
  act(() => {
    toast.dismiss();
  });
});

describe('Toaster', () => {
  it('expose une région de notifications nommée et affiche les variantes de toast', async () => {
    const user = userEvent.setup();
    renderToaster();

    expect(screen.getByRole('region', { name: /Notifications/ })).toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: 'Succès' }));
    await user.click(screen.getByRole('button', { name: 'Erreur' }));
    await user.click(screen.getByRole('button', { name: 'Information' }));
    await user.click(screen.getByRole('button', { name: 'Avertissement' }));
    await user.click(screen.getByRole('button', { name: 'Neutre' }));

    expect(await screen.findByText('Enregistrement réussi.')).toBeInTheDocument();
    expect(await screen.findByText('Échec de l’enregistrement.')).toBeInTheDocument();
    expect(await screen.findByText('Information utile.')).toBeInTheDocument();
    expect(await screen.findByText('Attention requise.')).toBeInTheDocument();
    expect(await screen.findByText('Message neutre.')).toBeInTheDocument();
  });

  it('localise le nom accessible de la région en arabe et transmet la direction RTL', () => {
    window.localStorage.setItem(LANGUAGE_STORAGE_KEY, 'ar');
    renderToaster();

    expect(document.documentElement.dir).toBe('rtl');
    expect(screen.getByRole('region', { name: /الإشعارات/ })).toBeInTheDocument();
  });
}, 30_000);
