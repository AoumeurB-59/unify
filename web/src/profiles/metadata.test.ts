import { describe, expect, it } from 'vitest';
import { makeProfileDetails } from '../test/fixtures';
import {
  indexProfiles,
  profileColor,
  profileDisplayDescription,
  profileDisplayName,
  profileLabel,
} from './metadata';

describe('métadonnées des Profils', () => {
  const details = makeProfileDetails({
    code: 'PROFIL_PERSONNALISE',
    nameFr: 'Accueil',
    nameAr: 'الاستقبال',
    nameEn: 'Welcome desk',
    descriptionFr: 'Description française',
    descriptionAr: null,
    descriptionEn: null,
    color: 'success',
  });

  it('indexe les Profils par code', () => {
    expect(indexProfiles([details]).get('PROFIL_PERSONNALISE')).toEqual(details);
  });

  it('choisit le nom selon la langue active et retombe sur le code', () => {
    expect(profileDisplayName(details, details.code, 'fr')).toBe('Accueil');
    expect(profileDisplayName(details, details.code, 'ar')).toBe('الاستقبال');
    expect(profileDisplayName(details, details.code, 'en')).toBe('Welcome desk');
    expect(profileDisplayName(undefined, 'INCONNU', 'en')).toBe('INCONNU');
  });

  it('choisit la description active puis retombe sur le français', () => {
    expect(profileDisplayDescription(details, 'fr')).toBe('Description française');
    expect(profileDisplayDescription(details, 'ar')).toBe('Description française');
    expect(profileDisplayDescription(details, 'en')).toBe('Description française');
    expect(
      profileDisplayDescription(
        { ...details, descriptionFr: null, descriptionEn: 'English description' },
        'en',
      ),
    ).toBe('English description');
    expect(profileDisplayDescription({ ...details, descriptionFr: null }, 'ar')).toBeNull();
    expect(profileDisplayDescription(undefined, 'fr')).toBeNull();
  });

  it('résout le libellé depuis la table indexée avec repli sur le code', () => {
    const byCode = indexProfiles([details]);
    expect(profileLabel(byCode, 'PROFIL_PERSONNALISE', 'fr')).toBe('Accueil');
    expect(profileLabel(byCode, 'PROFIL_PERSONNALISE', 'en')).toBe('Welcome desk');
    expect(profileLabel(byCode, 'INCONNU', 'ar')).toBe('INCONNU');
  });

  it('retombe sur la couleur neutre sans métadonnées', () => {
    expect(profileColor(details)).toBe('success');
    expect(profileColor(undefined)).toBe('neutral');
  });
});
