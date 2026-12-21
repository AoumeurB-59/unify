import { render, screen, within } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { LANGUAGE_STORAGE_KEY } from '../i18n/translations';
import { PreferencesProvider } from '../preferences/PreferencesProvider';
import { makeProfile } from '../test/fixtures';
import { ProfilePage } from './ProfilePage';

function renderProfile(language: 'fr' | 'ar' = 'fr') {
  window.localStorage.setItem(LANGUAGE_STORAGE_KEY, language);
  return render(
    <PreferencesProvider>
      <ProfilePage profile={makeProfile()} />
    </PreferencesProvider>,
  );
}

beforeEach(() => {
  window.localStorage.clear();
  vi.useFakeTimers();
  vi.setSystemTime(new Date('2026-12-21T14:05:00Z'));
});

afterEach(() => {
  vi.useRealTimers();
});

describe('ProfilePage en français', () => {
  it('affiche l’identité, l’e-mail et les Profils attribués', () => {
    renderProfile();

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

    const profiles = screen.getByRole('region', { name: 'Profils attribués' });
    const items = within(profiles).getAllByRole('listitem');
    expect(items.map((item) => item.textContent)).toEqual(['Administrateur', 'Élève / Adhérent']);
  });

  it('présente les formats régionaux français', () => {
    renderProfile();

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
});

describe('ProfilePage en arabe', () => {
  it('affiche les libellés arabes en RTL tout en gardant les valeurs et formats français', () => {
    renderProfile('ar');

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
  });
});
