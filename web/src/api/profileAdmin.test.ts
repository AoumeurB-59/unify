import { describe, expect, it, vi } from 'vitest';
import { makeProfileCatalogEntry } from '../test/fixtures';
import { HttpProfileApi, ProfileApiError, type ProfileInput } from './profile';

function jsonResponse(body: unknown, status = 200): Response {
  return new Response(JSON.stringify(body), {
    status,
    headers: { 'Content-Type': 'application/json' },
  });
}

const INPUT: ProfileInput = {
  nameFr: 'Accueil',
  nameAr: 'استقبال',
  nameEn: 'Welcome',
  descriptionFr: null,
  descriptionAr: null,
  descriptionEn: null,
  color: 'neutral',
  mfaRequired: true,
};

describe('API d’administration des Profils', () => {
  it('crée un Profil via POST /api/v1/profiles', async () => {
    const created = makeProfileCatalogEntry({ code: 'ACCUEIL', ...INPUT });
    const fetchImpl = vi.fn().mockResolvedValue(jsonResponse(created, 201));
    const api = new HttpProfileApi('http://api.example.test', fetchImpl);

    await expect(api.createProfile('jeton', INPUT)).resolves.toEqual(created);
    expect(fetchImpl).toHaveBeenCalledWith('http://api.example.test/api/v1/profiles', {
      method: 'POST',
      headers: {
        Accept: 'application/json',
        'Content-Type': 'application/json',
        Authorization: 'Bearer jeton',
      },
      body: JSON.stringify(INPUT),
    });
  });

  it('modifie un Profil via PUT /api/v1/profiles/{code}', async () => {
    const updated = makeProfileCatalogEntry({ code: 'ACCUEIL', ...INPUT, color: 'warning' });
    const fetchImpl = vi.fn().mockResolvedValue(jsonResponse(updated));
    const api = new HttpProfileApi('http://api.example.test', fetchImpl);
    const input = { ...INPUT, color: 'warning' as const };

    await expect(api.updateProfile('jeton', 'ACCUEIL', input)).resolves.toEqual(updated);
    expect(fetchImpl).toHaveBeenCalledWith('http://api.example.test/api/v1/profiles/ACCUEIL', {
      method: 'PUT',
      headers: {
        Accept: 'application/json',
        'Content-Type': 'application/json',
        Authorization: 'Bearer jeton',
      },
      body: JSON.stringify(input),
    });
  });

  it('supprime un Profil via DELETE /api/v1/profiles/{code} et propage les erreurs stables', async () => {
    const fetchImpl = vi
      .fn()
      .mockResolvedValueOnce(new Response(null, { status: 204 }))
      .mockResolvedValueOnce(
        jsonResponse({ code: 'PROFILE_ASSIGNED', message: 'Refusé.', details: [] }, 409),
      );
    const api = new HttpProfileApi('http://api.example.test', fetchImpl);

    await expect(api.deleteProfile('jeton', 'ACCUEIL')).resolves.toBeUndefined();
    expect(fetchImpl).toHaveBeenCalledWith('http://api.example.test/api/v1/profiles/ACCUEIL', {
      method: 'DELETE',
      headers: {
        Accept: 'application/json',
        Authorization: 'Bearer jeton',
      },
    });
    await expect(api.deleteProfile('jeton', 'ACCUEIL')).rejects.toMatchObject({
      name: 'ProfileApiError',
      status: 409,
      code: 'PROFILE_ASSIGNED',
    });
  });

  it('expose les détails de validation par champ sur un 400', async () => {
    const fetchImpl = vi.fn().mockResolvedValue(
      jsonResponse(
        {
          code: 'VALIDATION_ERROR',
          message: 'Champs invalides.',
          details: [{ field: 'nameFr', code: 'NAME_ALREADY_EXISTS' }],
        },
        400,
      ),
    );
    const api = new HttpProfileApi('http://api.example.test', fetchImpl);

    await expect(api.createProfile('jeton', INPUT)).rejects.toEqual(
      expect.objectContaining<Partial<ProfileApiError>>({
        status: 400,
        code: 'VALIDATION_ERROR',
        details: [{ field: 'nameFr', code: 'NAME_ALREADY_EXISTS' }],
      }),
    );
  });
});
