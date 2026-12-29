import { describe, expect, it, vi } from 'vitest';
import { TEST_PROFILE } from '../test/fixtures';
import { TEST_PROFILE_CATALOG } from '../test/fixtures';
import {
  DEFAULT_API_BASE_URL,
  HttpProfileApi,
  ProfileApiError,
  buildApiConfig,
  parseMyProfile,
  parsePendingEmailChange,
  parseProfileCatalog,
  parseProfileDetails,
  type FetchLike,
} from './profile';

function jsonResponse(body: unknown, status = 200): Response {
  return new Response(JSON.stringify(body), {
    status,
    headers: { 'Content-Type': 'application/json' },
  });
}

describe('configuration de l’API', () => {
  it('cible le backend local par défaut', () => {
    expect(buildApiConfig({}).baseUrl).toBe(DEFAULT_API_BASE_URL);
  });

  it('accepte une URL configurée sans barre oblique finale', () => {
    expect(buildApiConfig({ VITE_API_BASE_URL: 'https://api.example.test/' }).baseUrl).toBe(
      'https://api.example.test',
    );
  });
});

describe('parseMyProfile', () => {
  it('lit un profil valide', () => {
    expect(parseMyProfile(TEST_PROFILE)).toEqual(TEST_PROFILE);
  });

  it('rejette une réponse qui n’est pas un objet', () => {
    expect(() => parseMyProfile(null)).toThrow(ProfileApiError);
    expect(() => parseMyProfile('profil')).toThrow(ProfileApiError);
  });

  it('rejette un champ texte manquant ou mal typé', () => {
    expect(() => parseMyProfile({ ...TEST_PROFILE, email: 42 })).toThrow(ProfileApiError);
    expect(() => parseMyProfile({ ...TEST_PROFILE, lastName: undefined })).toThrow(ProfileApiError);
  });

  it('lit un téléphone présent ou absent (null) et rejette un type invalide', () => {
    expect(parseMyProfile({ ...TEST_PROFILE, phone: null }).phone).toBeNull();
    expect(parseMyProfile({ ...TEST_PROFILE, phone: '+33 6 12 34 56 78' }).phone).toBe(
      '+33 6 12 34 56 78',
    );
    expect(() => parseMyProfile({ ...TEST_PROFILE, phone: 42 })).toThrow(ProfileApiError);
    expect(() => parseMyProfile({ ...TEST_PROFILE, phone: undefined })).toThrow(ProfileApiError);
  });

  it('lit les champs de changement d’e-mail en attente, nullables, et rejette un type invalide', () => {
    expect(
      parseMyProfile({
        ...TEST_PROFILE,
        pendingEmail: 'nouvelle@example.test',
        pendingEmailExpiresAt: '2026-12-27T10:00:00Z',
      }),
    ).toMatchObject({
      pendingEmail: 'nouvelle@example.test',
      pendingEmailExpiresAt: '2026-12-27T10:00:00Z',
    });
    expect(
      parseMyProfile({ ...TEST_PROFILE, pendingEmail: null, pendingEmailExpiresAt: null }),
    ).toMatchObject({
      pendingEmail: null,
      pendingEmailExpiresAt: null,
    });
    expect(() => parseMyProfile({ ...TEST_PROFILE, pendingEmail: 42 })).toThrow(ProfileApiError);
    expect(() => parseMyProfile({ ...TEST_PROFILE, pendingEmail: undefined })).toThrow(
      ProfileApiError,
    );
    expect(() => parseMyProfile({ ...TEST_PROFILE, pendingEmailExpiresAt: 42 })).toThrow(
      ProfileApiError,
    );
    expect(() => parseMyProfile({ ...TEST_PROFILE, pendingEmailExpiresAt: undefined })).toThrow(
      ProfileApiError,
    );
  });

  it('accepte des codes de Profils dynamiques et rejette une liste invalide', () => {
    expect(
      parseMyProfile({ ...TEST_PROFILE, profiles: ['ADMINISTRATEUR', 'PROFIL_PERSONNALISE'] })
        .profiles,
    ).toEqual(['ADMINISTRATEUR', 'PROFIL_PERSONNALISE']);
    expect(() => parseMyProfile({ ...TEST_PROFILE, profiles: 'ADMINISTRATEUR' })).toThrow(
      ProfileApiError,
    );
    expect(() => parseMyProfile({ ...TEST_PROFILE, profiles: [42] })).toThrow(ProfileApiError);
    expect(() => parseMyProfile({ ...TEST_PROFILE, profiles: [''] })).toThrow(ProfileApiError);
  });

  it('lit les permissions effectives et les métadonnées d’affichage des Profils', () => {
    expect(parseMyProfile(TEST_PROFILE).effectivePermissions).toEqual(
      TEST_PROFILE.effectivePermissions,
    );
    expect(parseMyProfile(TEST_PROFILE).profileDetails).toEqual(TEST_PROFILE.profileDetails);
    expect(() =>
      parseMyProfile({ ...TEST_PROFILE, effectivePermissions: [{ module: 'identity' }] }),
    ).toThrow(ProfileApiError);
    expect(() => parseMyProfile({ ...TEST_PROFILE, effectivePermissions: undefined })).toThrow(
      ProfileApiError,
    );
    expect(() =>
      parseMyProfile({ ...TEST_PROFILE, profileDetails: [{ code: 'X', color: 'rose' }] }),
    ).toThrow(ProfileApiError);
    expect(() => parseMyProfile({ ...TEST_PROFILE, profileDetails: undefined })).toThrow(
      ProfileApiError,
    );
  });
});

describe('parseProfileDetails et parseProfileCatalog', () => {
  it('lit les métadonnées trilingues et la couleur', () => {
    expect(parseProfileDetails(TEST_PROFILE.profileDetails[0])).toEqual(
      TEST_PROFILE.profileDetails[0],
    );
    expect(
      parseProfileDetails({
        ...TEST_PROFILE.profileDetails[0],
        descriptionFr: null,
        descriptionAr: null,
        descriptionEn: null,
      }),
    ).toMatchObject({ descriptionFr: null, descriptionAr: null, descriptionEn: null });
  });

  it('rejette une couleur hors palette ou un champ manquant', () => {
    expect(() =>
      parseProfileDetails({ ...TEST_PROFILE.profileDetails[0], color: 'rainbow' }),
    ).toThrow(ProfileApiError);
    expect(() => parseProfileDetails({ ...TEST_PROFILE.profileDetails[0], nameEn: 42 })).toThrow(
      ProfileApiError,
    );
  });

  it('lit un catalogue complet de Profils', () => {
    expect(parseProfileCatalog(TEST_PROFILE_CATALOG)).toEqual(TEST_PROFILE_CATALOG);
    expect(() => parseProfileCatalog(null)).toThrow(ProfileApiError);
    expect(() => parseProfileCatalog([{ ...TEST_PROFILE_CATALOG[0], accountCount: -1 }])).toThrow(
      ProfileApiError,
    );
  });
});

describe('parsePendingEmailChange', () => {
  it('lit une demande en attente valide et rejette une réponse invalide', () => {
    const pending = {
      pendingEmail: 'nouvelle@example.test',
      pendingEmailExpiresAt: '2026-12-27T10:00:00Z',
    };
    expect(parsePendingEmailChange(pending)).toEqual(pending);
    expect(() => parsePendingEmailChange(null)).toThrow(ProfileApiError);
    expect(() => parsePendingEmailChange({ ...pending, pendingEmail: 42 })).toThrow(
      ProfileApiError,
    );
    expect(() => parsePendingEmailChange({ ...pending, pendingEmailExpiresAt: null })).toThrow(
      ProfileApiError,
    );
  });
});

describe('HttpProfileApi', () => {
  it('appelle GET /api/v1/me avec le jeton d’accès et retourne le profil', async () => {
    const fetchImpl = vi.fn<FetchLike>().mockResolvedValue(jsonResponse(TEST_PROFILE));
    const api = new HttpProfileApi('http://api.example.test', fetchImpl);

    await expect(api.getMyProfile('jeton-123')).resolves.toEqual(TEST_PROFILE);
    expect(fetchImpl).toHaveBeenCalledWith('http://api.example.test/api/v1/me', {
      method: 'GET',
      headers: {
        Accept: 'application/json',
        Authorization: 'Bearer jeton-123',
      },
    });
  });

  it('signale une erreur HTTP avec son statut, son code et ses détails', async () => {
    const fetchImpl = vi.fn<FetchLike>().mockResolvedValue(
      jsonResponse(
        {
          code: 'PERSON_ANONYMIZED',
          message: 'Personne anonymisée.',
          details: [],
        },
        409,
      ),
    );
    const api = new HttpProfileApi('http://api.example.test', fetchImpl);

    await expect(api.getMyProfile('jeton')).rejects.toMatchObject({
      name: 'ProfileApiError',
      status: 409,
      code: 'PERSON_ANONYMIZED',
      details: [],
    });
  });

  it('signale une erreur HTTP sans corps exploitable avec son statut', async () => {
    const fetchImpl = vi
      .fn<FetchLike>()
      .mockResolvedValue(new Response('', { status: 401, statusText: 'Unauthorized' }));
    const api = new HttpProfileApi('http://api.example.test', fetchImpl);

    await expect(api.getMyProfile('jeton-expire')).rejects.toMatchObject({
      name: 'ProfileApiError',
      status: 401,
      code: null,
      details: [],
    });
  });

  it('modifie les champs éditables via PUT /api/v1/me/person et retourne le profil actualisé', async () => {
    const updated = {
      ...TEST_PROFILE,
      lastName: 'Martin',
      firstName: 'Claire',
      phone: null,
    };
    const fetchImpl = vi.fn<FetchLike>().mockResolvedValue(jsonResponse(updated));
    const api = new HttpProfileApi('http://api.example.test', fetchImpl);

    await expect(
      api.updateMyPerson('jeton-123', {
        lastName: ' Martin ',
        firstName: 'Claire',
        birthDate: '1990-05-12',
        phone: null,
      }),
    ).resolves.toEqual(updated);
    expect(fetchImpl).toHaveBeenCalledWith('http://api.example.test/api/v1/me/person', {
      method: 'PUT',
      headers: {
        Accept: 'application/json',
        'Content-Type': 'application/json',
        Authorization: 'Bearer jeton-123',
      },
      body: JSON.stringify({
        lastName: ' Martin ',
        firstName: 'Claire',
        birthDate: '1990-05-12',
        phone: null,
      }),
    });
  });

  it('confirme un changement d’e-mail via POST public sans Authorization', async () => {
    const fetchImpl = vi.fn<FetchLike>().mockResolvedValue(new Response(null, { status: 204 }));
    const api = new HttpProfileApi('http://api.example.test', fetchImpl);

    await expect(api.confirmEmailChange('jeton-public-123')).resolves.toBeUndefined();
    expect(fetchImpl).toHaveBeenCalledWith('http://api.example.test/api/v1/email-changes/confirm', {
      method: 'POST',
      headers: {
        Accept: 'application/json',
        'Content-Type': 'application/json',
      },
      body: JSON.stringify({ token: 'jeton-public-123' }),
    });
  });

  it('expose l’erreur stable d’un jeton de confirmation invalide', async () => {
    const fetchImpl = vi.fn<FetchLike>().mockResolvedValue(
      jsonResponse(
        {
          code: 'INVALID_EMAIL_CHANGE_TOKEN',
          message: 'Le lien de confirmation est invalide, expiré ou déjà utilisé.',
          details: [],
        },
        400,
      ),
    );
    const api = new HttpProfileApi('http://api.example.test', fetchImpl);

    await expect(api.confirmEmailChange('jeton-expire')).rejects.toMatchObject({
      name: 'ProfileApiError',
      status: 400,
      code: 'INVALID_EMAIL_CHANGE_TOKEN',
    });
  });

  it('expose les erreurs de validation par champ lors de la mise à jour', async () => {
    const fetchImpl = vi.fn<FetchLike>().mockResolvedValue(
      jsonResponse(
        {
          code: 'VALIDATION_ERROR',
          message: 'Champs invalides.',
          details: [
            { field: 'lastName', code: 'REQUIRED' },
            { field: 'phone', code: 'TOO_LONG' },
          ],
        },
        400,
      ),
    );
    const api = new HttpProfileApi('http://api.example.test', fetchImpl);

    await expect(
      api.updateMyPerson('jeton-123', {
        lastName: '',
        firstName: 'Claire',
        birthDate: '1990-05-12',
        phone: '',
      }),
    ).rejects.toMatchObject({
      name: 'ProfileApiError',
      status: 400,
      code: 'VALIDATION_ERROR',
      details: [
        { field: 'lastName', code: 'REQUIRED' },
        { field: 'phone', code: 'TOO_LONG' },
      ],
    });
  });

  it('signale une réponse illisible', async () => {
    const fetchImpl = vi.fn<FetchLike>().mockResolvedValue(jsonResponse({ email: 'x' }));
    const api = new HttpProfileApi('http://api.example.test', fetchImpl);

    await expect(api.getMyProfile('jeton')).rejects.toBeInstanceOf(ProfileApiError);
  });

  it('demande un changement d’e-mail via PUT /api/v1/me/email avec la langue choisie', async () => {
    const pending = {
      pendingEmail: 'nouvelle@example.test',
      pendingEmailExpiresAt: '2026-12-27T10:00:00Z',
    };
    const fetchImpl = vi.fn<FetchLike>().mockResolvedValue(jsonResponse(pending, 202));
    const api = new HttpProfileApi('http://api.example.test', fetchImpl);

    await expect(
      api.requestEmailChange('jeton-123', { email: 'nouvelle@example.test', language: 'ar' }),
    ).resolves.toEqual(pending);
    expect(fetchImpl).toHaveBeenCalledWith('http://api.example.test/api/v1/me/email', {
      method: 'PUT',
      headers: {
        Accept: 'application/json',
        'Content-Type': 'application/json',
        Authorization: 'Bearer jeton-123',
      },
      body: JSON.stringify({ email: 'nouvelle@example.test', language: 'ar' }),
    });
  });

  it('retourne null pour une demande sans changement (204) et propage les erreurs de validation', async () => {
    const noContent = vi
      .fn<FetchLike>()
      .mockResolvedValue(new Response(null, { status: 204 }))
      .mockResolvedValueOnce(
        jsonResponse(
          {
            code: 'PERSON_EMAIL_ALREADY_EXISTS',
            message: 'Déjà utilisé.',
            details: [],
          },
          409,
        ),
      );
    const api = new HttpProfileApi('http://api.example.test', noContent);

    await expect(
      api.requestEmailChange('jeton', { email: 'x@example.test', language: 'fr' }),
    ).rejects.toMatchObject({
      name: 'ProfileApiError',
      status: 409,
      code: 'PERSON_EMAIL_ALREADY_EXISTS',
    });
    await expect(
      api.requestEmailChange('jeton', { email: 'x@example.test', language: 'fr' }),
    ).resolves.toBeNull();
  });

  it('annule la demande via DELETE /api/v1/me/email et signale les erreurs', async () => {
    const fetchImpl = vi
      .fn<FetchLike>()
      .mockResolvedValueOnce(new Response(null, { status: 204 }))
      .mockResolvedValueOnce(
        jsonResponse({ code: 'ACCESS_DENIED', message: 'Refusé.', details: [] }, 403),
      );
    const api = new HttpProfileApi('http://api.example.test', fetchImpl);

    await expect(api.cancelEmailChange('jeton-123')).resolves.toBeUndefined();
    expect(fetchImpl).toHaveBeenCalledWith('http://api.example.test/api/v1/me/email', {
      method: 'DELETE',
      headers: {
        Accept: 'application/json',
        Authorization: 'Bearer jeton-123',
      },
    });
    await expect(api.cancelEmailChange('jeton-123')).rejects.toMatchObject({
      status: 403,
      code: 'ACCESS_DENIED',
    });
  });

  it('appelle GET /api/v1/profiles avec le jeton d’accès et retourne le catalogue', async () => {
    const fetchImpl = vi.fn<FetchLike>().mockResolvedValue(jsonResponse(TEST_PROFILE_CATALOG));
    const api = new HttpProfileApi('http://api.example.test', fetchImpl);

    await expect(api.listProfiles('jeton-123')).resolves.toEqual(TEST_PROFILE_CATALOG);
    expect(fetchImpl).toHaveBeenCalledWith('http://api.example.test/api/v1/profiles', {
      method: 'GET',
      headers: {
        Accept: 'application/json',
        Authorization: 'Bearer jeton-123',
      },
    });
  });

  it('propage les erreurs stables du catalogue des Profils', async () => {
    const fetchImpl = vi
      .fn<FetchLike>()
      .mockResolvedValue(
        jsonResponse({ code: 'ACCESS_DENIED', message: 'Accès refusé.', details: [] }, 403),
      );
    const api = new HttpProfileApi('http://api.example.test', fetchImpl);

    await expect(api.listProfiles('jeton')).rejects.toMatchObject({
      name: 'ProfileApiError',
      status: 403,
      code: 'ACCESS_DENIED',
    });
  });

  it('utilise fetch global par défaut', async () => {
    const fetchMock = vi.fn<FetchLike>().mockResolvedValue(jsonResponse(TEST_PROFILE));
    vi.stubGlobal('fetch', fetchMock);

    const api = new HttpProfileApi('http://api.example.test');
    await expect(api.getMyProfile('jeton')).resolves.toEqual(TEST_PROFILE);
    expect(fetchMock).toHaveBeenCalledOnce();
    vi.unstubAllGlobals();
  });
});
