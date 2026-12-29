import userEvent from '@testing-library/user-event';
import { act, render, screen, waitFor, within } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { Toaster, toast } from '@/components/ui/sonner';
import { resetActiveDesignSystem } from '@/design-system/active';
import { LANGUAGE_STORAGE_KEY } from '@/i18n/translations';
import { PreferencesProvider } from '@/preferences/PreferencesProvider';
import DesignSystemShowcase from './DesignSystemShowcase';

function renderShowcase() {
  return render(
    <PreferencesProvider>
      <Toaster visibleToasts={10} />
      <DesignSystemShowcase />
    </PreferencesProvider>,
  );
}

beforeEach(() => {
  window.localStorage.clear();
  window.history.replaceState({}, '', '/');
  document.documentElement.lang = 'fr';
  document.documentElement.dir = 'ltr';
  delete document.documentElement.dataset.theme;
  document.documentElement.style.cssText = '';
  resetActiveDesignSystem();
});

afterEach(() => {
  act(() => {
    toast.dismiss();
  });
  vi.restoreAllMocks();
});

describe('DesignSystemShowcase', () => {
  it('présente les tokens, les spécimens typographiques et tous les composants et motifs en français', () => {
    renderShowcase();

    expect(
      screen.getByRole('heading', { level: 2, name: 'Vitrine du design system' }),
    ).toBeInTheDocument();
    expect(screen.getByRole('heading', { level: 4, name: 'Palette claire' })).toBeInTheDocument();
    expect(screen.getByRole('heading', { level: 4, name: 'Palette sombre' })).toBeInTheDocument();
    expect(screen.getAllByText('#4338CA').length).toBeGreaterThan(0);
    expect(screen.getAllByText('#A5B4FC').length).toBeGreaterThan(0);
    expect(screen.getAllByText('neutral.borderStrong').length).toBeGreaterThan(0);

    expect(screen.getByText('Spécimen latin (français)')).toBeInTheDocument();
    expect(screen.getByText('Spécimen arabe')).toBeInTheDocument();
    expect(screen.getByText('Spécimen monospace (identifiants)')).toBeInTheDocument();
    expect(screen.getByText(/Portez ce vieux whisky/)).toBeInTheDocument();
    expect(screen.getByText(/نص تجريبي باللغة العربية/)).toBeInTheDocument();
    expect(screen.getByText('16px')).toBeInTheDocument();
    expect(screen.getByText('600')).toBeInTheDocument();

    expect(screen.getByRole('heading', { level: 4, name: 'Boutons' })).toBeInTheDocument();
    expect(screen.getByRole('heading', { level: 4, name: 'Badges' })).toBeInTheDocument();
    expect(screen.getByRole('heading', { level: 4, name: 'Alertes' })).toBeInTheDocument();
    expect(
      screen.getByRole('heading', { level: 4, name: 'Champs de formulaire' }),
    ).toBeInTheDocument();
    expect(screen.getByRole('heading', { level: 4, name: 'Cartes' })).toBeInTheDocument();
    expect(
      screen.getByRole('heading', { level: 4, name: 'Dialogues, feuilles et menus' }),
    ).toBeInTheDocument();
    expect(
      screen.getByRole('heading', { level: 4, name: 'Retours et chargement' }),
    ).toBeInTheDocument();

    expect(screen.getByRole('button', { name: 'Primaire' })).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Destructif' })).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Icône' })).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Désactivé' })).toBeDisabled();
    expect(screen.getAllByRole('alert')).toHaveLength(5);
    expect(screen.getAllByText('Message de démonstration de l’alerte.')).toHaveLength(4);

    expect(screen.getByLabelText('Nom')).toHaveAttribute('placeholder', 'Nom de la personne');
    expect(screen.getByLabelText('E-mail')).toHaveAttribute('aria-invalid', 'true');
    expect(screen.getByLabelText('Notes')).toBeInTheDocument();
    expect(screen.getByLabelText('Profil')).toBeInTheDocument();
    expect(screen.getByRole('checkbox', { name: 'Accepter les conditions' })).toBeInTheDocument();
    expect(screen.getByRole('switch', { name: 'Notifications activées' })).toHaveAttribute(
      'aria-checked',
      'true',
    );
    expect(screen.getByRole('radiogroup', { name: 'Mode d’affichage' })).toBeInTheDocument();

    expect(screen.getByRole('img', { name: 'Avatar de Marie Dupont' })).toHaveTextContent('MD');

    expect(
      screen.getByRole('heading', { level: 3, name: 'Motifs transverses' }),
    ).toBeInTheDocument();
    expect(screen.getAllByRole('button', { name: 'Créer une Personne' })).toHaveLength(2);
    expect(screen.getByText('1 250')).toBeInTheDocument();
    expect(screen.getByText('Aucune Personne enregistrée')).toBeInTheDocument();
    expect(
      screen.getByRole('table', { name: 'Exemple de tableau de données' }),
    ).toBeInTheDocument();
    expect(screen.getByText('Marie Dupont')).toBeInTheDocument();
    expect(screen.getByRole('search', { name: 'Filtres de démonstration' })).toBeInTheDocument();
    expect(screen.getByText('Chargement impossible')).toBeInTheDocument();
    expect(screen.getByRole('status', { name: 'Chargement d’une liste…' })).toBeInTheDocument();
    expect(screen.getByRole('status', { name: 'Chargement d’un tableau…' })).toBeInTheDocument();
    expect(screen.getByLabelText('Langue')).toHaveValue('fr');
    expect(document.documentElement.dir).toBe('ltr');
  });

  it('présente la vitrine en arabe avec la direction RTL', () => {
    window.localStorage.setItem(LANGUAGE_STORAGE_KEY, 'ar');
    renderShowcase();

    expect(
      screen.getByRole('heading', { level: 2, name: 'واجهة نظام التصميم' }),
    ).toBeInTheDocument();
    expect(screen.getByRole('heading', { level: 4, name: 'الأزرار' })).toBeInTheDocument();
    expect(screen.getByLabelText('اللغة')).toHaveValue('ar');
    expect(document.documentElement.dir).toBe('rtl');
    expect(screen.getByText(/Portez ce vieux whisky/)).toBeInTheDocument();
    expect(screen.getByText(/نص تجريبي باللغة العربية/)).toBeInTheDocument();
  });

  it('présente la vitrine en anglais avec la direction LTR', () => {
    window.localStorage.setItem(LANGUAGE_STORAGE_KEY, 'en');
    renderShowcase();

    expect(
      screen.getByRole('heading', { level: 2, name: 'Design system showcase' }),
    ).toBeInTheDocument();
    expect(screen.getByRole('heading', { level: 4, name: 'Buttons' })).toBeInTheDocument();
    expect(screen.getByLabelText('Language')).toHaveValue('en');
    expect(document.documentElement.lang).toBe('en');
    expect(document.documentElement.dir).toBe('ltr');
    expect(screen.getByText('Latin specimen (French)')).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Primary' })).toBeInTheDocument();
  });

  it('bascule le thème clair et sombre depuis la vitrine', async () => {
    const user = userEvent.setup();
    renderShowcase();

    expect(document.documentElement.dataset.theme).toBe('light');
    await user.click(screen.getByRole('button', { name: 'Passer au thème sombre' }));
    expect(document.documentElement.dataset.theme).toBe('dark');
    expect(screen.getByRole('button', { name: 'Passer au thème clair' })).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Suivre le système' })).toBeInTheDocument();
    expect(screen.getByRole('heading', { level: 4, name: 'Palette claire' })).toBeInTheDocument();
    expect(screen.getByRole('heading', { level: 4, name: 'Palette sombre' })).toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: 'Suivre le système' }));
    expect(document.documentElement.dataset.theme).toBe('light');
  });

  it('démontre dialogues, feuilles, menus, infobulles, onglets et formulaires accessibles', async () => {
    const user = userEvent.setup();
    renderShowcase();

    const dialogTrigger = screen.getByRole('button', { name: 'Ouvrir le dialogue' });
    await user.click(dialogTrigger);
    const dialog = screen.getByRole('dialog', { name: 'Titre du dialogue' });
    expect(dialog).toHaveAccessibleDescription(
      'Contenu modal accessible avec focus piégé, fermeture par Échap et retour du focus.',
    );
    expect(dialog.contains(document.activeElement)).toBe(true);
    for (let index = 0; index < 5; index += 1) {
      await user.tab();
      expect(dialog.contains(document.activeElement)).toBe(true);
    }
    await user.keyboard('{Escape}');
    await waitFor(() => {
      expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
    });
    expect(dialogTrigger).toHaveFocus();

    const sheetTrigger = screen.getByRole('button', { name: 'Ouvrir la feuille' });
    await user.click(sheetTrigger);
    expect(screen.getByRole('dialog', { name: 'Titre de la feuille' })).toBeInTheDocument();
    await user.keyboard('{Escape}');
    await waitFor(() => {
      expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
    });
    expect(sheetTrigger).toHaveFocus();

    const menuTrigger = screen.getByRole('button', { name: 'Ouvrir le menu' });
    await user.click(menuTrigger);
    const menu = await screen.findByRole('menu');
    expect(within(menu).getByRole('menuitem', { name: /Modifier/ })).toBeInTheDocument();
    await user.click(within(menu).getByRole('menuitem', { name: 'Dupliquer' }));
    await waitFor(() => {
      expect(screen.queryByRole('menu')).not.toBeInTheDocument();
    });

    const tooltipTrigger = screen.getByRole('button', { name: 'Afficher l’infobulle' });
    await user.hover(tooltipTrigger);
    expect(await screen.findByRole('tooltip')).toHaveTextContent(
      'Aide contextuelle associée à l’action.',
    );
    await user.keyboard('{Escape}');
    await waitFor(() => {
      expect(screen.queryByRole('tooltip')).not.toBeInTheDocument();
    });

    const detailsTab = screen.getByRole('tab', { name: 'Détails' });
    expect(detailsTab).toHaveAttribute('aria-selected', 'false');
    await user.click(detailsTab);
    expect(detailsTab).toHaveAttribute('aria-selected', 'true');
    expect(screen.getByRole('tabpanel')).toHaveTextContent('Contenu de l’onglet Détails.');

    const checkbox = screen.getByRole('checkbox', { name: 'Accepter les conditions' });
    await user.click(checkbox);
    expect(checkbox).toBeChecked();
    const toggle = screen.getByRole('switch', { name: 'Notifications activées' });
    await user.click(toggle);
    expect(toggle).toHaveAttribute('aria-checked', 'false');
    const darkRadio = screen.getByRole('radio', { name: 'Sombre' });
    await user.click(darkRadio);
    expect(darkRadio).toHaveAttribute('aria-checked', 'true');
    await user.type(screen.getByLabelText('Nom'), 'Amina');
    expect(screen.getByLabelText('Nom')).toHaveValue('Amina');

    const filterBar = screen.getByRole('search', { name: 'Filtres de démonstration' });
    await user.click(within(filterBar).getByRole('button', { name: 'Filtrer' }));
    expect(window.location.pathname).toBe('/');
  });

  it('affiche les notifications toast et recharge les erreurs depuis la vitrine', async () => {
    const user = userEvent.setup();
    renderShowcase();

    await user.click(screen.getByRole('button', { name: 'Notification de succès' }));
    expect(await screen.findByText('Modifications enregistrées.')).toBeInTheDocument();
    await user.click(screen.getByRole('button', { name: 'Notification d’erreur' }));
    expect(await screen.findByText('Échec de l’enregistrement.')).toBeInTheDocument();
    await user.click(screen.getByRole('button', { name: 'Notification d’information' }));
    expect(await screen.findByText('Une nouvelle version est disponible.')).toBeInTheDocument();
    await user.click(screen.getByRole('button', { name: 'Notification d’avertissement' }));
    expect(
      await screen.findByText('Des modifications ne sont pas enregistrées.'),
    ).toBeInTheDocument();
    await user.click(screen.getByRole('button', { name: 'Notification neutre' }));
    expect(await screen.findByText('Message d’information générale.')).toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: 'Réessayer' }));
    expect(await screen.findByText('Nouvelle tentative de chargement.')).toBeInTheDocument();
  });
}, 30_000);
