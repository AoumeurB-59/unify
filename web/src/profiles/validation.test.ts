import { describe, expect, it } from 'vitest';
import { toProfileInput, validateProfileForm, type ProfileFormValues } from './validation';

const VALID_VALUES: ProfileFormValues = {
  nameFr: '  Accueil  ',
  nameAr: '  استقبال  ',
  nameEn: '  Welcome  ',
  descriptionFr: '  Description  ',
  descriptionAr: '   ',
  descriptionEn: '',
  color: 'info',
  mfaRequired: false,
};

describe('validation du formulaire de Profil', () => {
  it('accepte un formulaire valide et normalise les valeurs', () => {
    expect(validateProfileForm(VALID_VALUES)).toEqual({});
    expect(toProfileInput(VALID_VALUES)).toEqual({
      nameFr: 'Accueil',
      nameAr: 'استقبال',
      nameEn: 'Welcome',
      descriptionFr: 'Description',
      descriptionAr: null,
      descriptionEn: null,
      color: 'info',
      mfaRequired: false,
    });
  });

  it('exige les trois noms et limite leur longueur à 80 caractères', () => {
    expect(
      validateProfileForm({
        ...VALID_VALUES,
        nameFr: '   ',
        nameAr: '',
        nameEn: 'x'.repeat(81),
      }),
    ).toEqual({
      nameFr: 'profiles.validation.required',
      nameAr: 'profiles.validation.required',
      nameEn: 'profiles.validation.tooLong',
    });
  });

  it('limite chaque description à 500 caractères sans l’exiger', () => {
    expect(
      validateProfileForm({
        ...VALID_VALUES,
        descriptionFr: 'd'.repeat(501),
        descriptionAr: ' ',
        descriptionEn: '',
      }),
    ).toEqual({ descriptionFr: 'profiles.validation.tooLong' });
  });

  it('refuse une couleur hors palette', () => {
    expect(
      validateProfileForm({
        ...VALID_VALUES,
        color: 'rose' as ProfileFormValues['color'],
      }),
    ).toEqual({ color: 'profiles.validation.invalidColor' });
  });
});
