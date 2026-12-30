import { describe, expect, it } from 'vitest';
import {
  personFieldErrorKey,
  validateEmailChangeForm,
  validatePersonForm,
  validateProfileForm,
  type PersonFormValues,
  type ProfileFormValues,
} from './validation';

const VALID_VALUES: PersonFormValues = {
  lastName: 'Dupont',
  firstName: 'Marie',
  birthDate: '1990-05-12',
  email: 'marie.dupont@example.test',
  phone: '+33 6 12 34 56 78',
};

const TODAY = new Date(2026, 11, 22);

describe('validatePersonForm', () => {
  it('accepte une Personne complète et valide', () => {
    expect(validatePersonForm(VALID_VALUES, TODAY)).toEqual({});
  });

  it('accepte un téléphone vide', () => {
    expect(validatePersonForm({ ...VALID_VALUES, phone: '   ' }, TODAY)).toEqual({});
  });

  it('exige nom, prénom, date de naissance et e-mail', () => {
    expect(
      validatePersonForm(
        { lastName: ' ', firstName: '', birthDate: '', email: '  ', phone: '' },
        TODAY,
      ),
    ).toEqual({
      lastName: 'REQUIRED',
      firstName: 'REQUIRED',
      birthDate: 'REQUIRED',
      email: 'REQUIRED',
    });
  });

  it('rejette les champs trop longs', () => {
    expect(
      validatePersonForm(
        {
          lastName: 'a'.repeat(201),
          firstName: 'b'.repeat(201),
          birthDate: '1990-05-12',
          email: `${'c'.repeat(320)}@example.test`,
          phone: '0'.repeat(41),
        },
        TODAY,
      ),
    ).toEqual({
      lastName: 'TOO_LONG',
      firstName: 'TOO_LONG',
      email: 'TOO_LONG',
      phone: 'TOO_LONG',
    });
  });

  it('accepte exactement les longueurs maximales', () => {
    expect(
      validatePersonForm(
        {
          lastName: 'a'.repeat(200),
          firstName: 'b'.repeat(200),
          birthDate: '1990-05-12',
          email: `${'c'.repeat(307)}@example.test`,
          phone: '+33 6 12 34 56 78',
        },
        TODAY,
      ),
    ).toEqual({});
  });

  it('rejette un numéro de téléphone invalide', () => {
    for (const phone of [
      '+213 6 552233446699888998888',
      '1234567',
      '1234567890123456',
      '0612345678abc',
    ]) {
      expect(validatePersonForm({ ...VALID_VALUES, phone }, TODAY)).toEqual({
        phone: 'INVALID_PHONE',
      });
    }
    for (const phone of ['0612345678', '+33 (0)6 12 34 56 78', '+213 6 55 22 33 44']) {
      expect(validatePersonForm({ ...VALID_VALUES, phone }, TODAY)).toEqual({});
    }
  });

  it('rejette une adresse e-mail invalide', () => {
    expect(validatePersonForm({ ...VALID_VALUES, email: 'pas-un-email' }, TODAY)).toEqual({
      email: 'INVALID_EMAIL',
    });
    expect(validatePersonForm({ ...VALID_VALUES, email: 'marie@example' }, TODAY)).toEqual({
      email: 'INVALID_EMAIL',
    });
    expect(
      validatePersonForm({ ...VALID_VALUES, email: 'marie dupont@example.test' }, TODAY),
    ).toEqual({ email: 'INVALID_EMAIL' });
  });

  it('rejette une date de naissance future ou mal formée', () => {
    expect(validatePersonForm({ ...VALID_VALUES, birthDate: '2026-12-23' }, TODAY)).toEqual({
      birthDate: 'INVALID_BIRTH_DATE',
    });
    expect(validatePersonForm({ ...VALID_VALUES, birthDate: '2026-02-30' }, TODAY)).toEqual({
      birthDate: 'INVALID_BIRTH_DATE',
    });
    expect(validatePersonForm({ ...VALID_VALUES, birthDate: '12/05/1990' }, TODAY)).toEqual({
      birthDate: 'INVALID_BIRTH_DATE',
    });
  });

  it('accepte la date du jour', () => {
    expect(validatePersonForm({ ...VALID_VALUES, birthDate: '2026-12-22' }, TODAY)).toEqual({});
  });
});

const VALID_PROFILE_VALUES: ProfileFormValues = {
  lastName: 'Dupont',
  firstName: 'Marie',
  birthDate: '1990-05-12',
  phone: '+33 6 12 34 56 78',
};

describe('validateProfileForm', () => {
  it('accepte nom, prénom et téléphone valides', () => {
    expect(validateProfileForm(VALID_PROFILE_VALUES)).toEqual({});
  });

  it('accepte un téléphone vide', () => {
    expect(validateProfileForm({ ...VALID_PROFILE_VALUES, phone: '   ' })).toEqual({});
  });

  it('exige nom et prénom et trim les espaces', () => {
    expect(
      validateProfileForm({
        lastName: '  Dupont  ',
        firstName: '\t ',
        birthDate: '1990-05-12',
        phone: '',
      }),
    ).toEqual({
      firstName: 'REQUIRED',
    });
    expect(
      validateProfileForm({ lastName: '', firstName: '', birthDate: '1990-05-12', phone: '' }),
    ).toEqual({
      lastName: 'REQUIRED',
      firstName: 'REQUIRED',
    });
  });

  it('rejette les champs trop longs', () => {
    expect(
      validateProfileForm({
        lastName: 'a'.repeat(201),
        firstName: 'b'.repeat(201),
        birthDate: '1990-05-12',
        phone: '0'.repeat(41),
      }),
    ).toEqual({
      lastName: 'TOO_LONG',
      firstName: 'TOO_LONG',
      phone: 'TOO_LONG',
    });
  });

  it('accepte exactement les longueurs maximales', () => {
    expect(
      validateProfileForm({
        lastName: 'a'.repeat(200),
        firstName: 'b'.repeat(200),
        birthDate: '1990-05-12',
        phone: '+33 6 12 34 56 78',
      }),
    ).toEqual({});
  });

  it('rejette un numéro de téléphone invalide', () => {
    expect(
      validateProfileForm({
        ...VALID_PROFILE_VALUES,
        phone: '+213 6 552233446699888998888',
      }),
    ).toEqual({ phone: 'INVALID_PHONE' });
    expect(validateProfileForm({ ...VALID_PROFILE_VALUES, phone: '0612345678abc' })).toEqual({
      phone: 'INVALID_PHONE',
    });
  });

  it('exige une date de naissance et rejette une date future ou mal formée', () => {
    expect(validateProfileForm({ ...VALID_PROFILE_VALUES, birthDate: '  ' }, TODAY)).toEqual({
      birthDate: 'REQUIRED',
    });
    expect(
      validateProfileForm({ ...VALID_PROFILE_VALUES, birthDate: '2026-12-23' }, TODAY),
    ).toEqual({ birthDate: 'INVALID_BIRTH_DATE' });
    expect(
      validateProfileForm({ ...VALID_PROFILE_VALUES, birthDate: '2026-02-30' }, TODAY),
    ).toEqual({ birthDate: 'INVALID_BIRTH_DATE' });
    expect(
      validateProfileForm({ ...VALID_PROFILE_VALUES, birthDate: '12/05/1990' }, TODAY),
    ).toEqual({ birthDate: 'INVALID_BIRTH_DATE' });
  });

  it('accepte la date du jour pour la date de naissance', () => {
    expect(
      validateProfileForm({ ...VALID_PROFILE_VALUES, birthDate: '2026-12-22' }, TODAY),
    ).toEqual({});
  });
});

describe('validateEmailChangeForm', () => {
  it('accepte une adresse valide et normalise la validation', () => {
    expect(validateEmailChangeForm({ email: '  Nouvelle.Adresse@Example.TEST  ' })).toEqual({});
  });

  it('signale une adresse requise, trop longue ou invalide', () => {
    expect(validateEmailChangeForm({ email: '   ' })).toEqual({ email: 'REQUIRED' });
    expect(validateEmailChangeForm({ email: `${'a'.repeat(310)}@example.test` })).toEqual({
      email: 'TOO_LONG',
    });
    expect(validateEmailChangeForm({ email: 'pas-un-email' })).toEqual({
      email: 'INVALID_EMAIL',
    });
  });

  it('associe chaque code de champ à une clé de traduction, dont la langue invalide', () => {
    expect(personFieldErrorKey('INVALID_EMAIL')).toBe('persons.validation.invalidEmail');
    expect(personFieldErrorKey('INVALID_PHONE')).toBe('persons.validation.invalidPhone');
    expect(personFieldErrorKey('INVALID_LANGUAGE')).toBe('persons.validation.invalidLanguage');
    expect(personFieldErrorKey('EMAIL_ALREADY_EXISTS')).toBe(
      'persons.validation.emailAlreadyExists',
    );
  });
});
