import { describe, expect, it, vi } from 'vitest';
import {
  HttpPersonApi,
  PersonApiError,
  parsePerson,
  parsePersonPage,
  type FetchLike,
} from './persons';

const PERSON = {
  id: '00000000-0000-0000-0000-000000000010',
  lastName: 'Dupont',
  firstName: 'Marie',
  birthDate: '1990-05-12',
  email: 'marie.dupont@example.test',
  phone: '+33 6 12 34 56 78',
  pendingEmail: null,
  pendingEmailExpiresAt: null,
};

const PAGE = {
  items: [PERSON],
  page: 0,
  size: 20,
  totalElements: 1,
  totalPages: 1,
};

function jsonResponse(body: unknown, status = 200): Response {
  return new Response(JSON.stringify(body), {
    status,
    headers: { 'Content-Type': 'application/json' },
  });
}

describe('parsePerson', () => {
  it('lit une Personne valide avec ou sans téléphone', () => {
    expect(parsePerson(PERSON)).toEqual(PERSON);
    expect(parsePerson({ ...PERSON, phone: null })).toEqual({ ...PERSON, phone: null });
  });

  it('rejette une réponse qui n’est pas un objet ou dont un champ manque', () => {
    expect(() => parsePerson(null)).toThrow(PersonApiError);
    expect(() => parsePerson('personne')).toThrow(PersonApiError);
    expect(() => parsePerson({ ...PERSON, id: 42 })).toThrow(PersonApiError);
    expect(() => parsePerson({ ...PERSON, phone: undefined })).toThrow(PersonApiError);
    expect(() => parsePerson({ ...PERSON, lastName: null })).toThrow(PersonApiError);
    expect(() => parsePerson({ ...PERSON, pendingEmail: undefined })).toThrow(PersonApiError);
    expect(() => parsePerson({ ...PERSON, pendingEmailExpiresAt: 12 })).toThrow(PersonApiError);
  });
});

describe('parsePersonPage', () => {
  it('lit une page valide', () => {
    expect(parsePersonPage(PAGE)).toEqual(PAGE);
  });

  it('rejette une page invalide', () => {
    expect(() => parsePersonPage({ ...PAGE, items: 'non' })).toThrow(PersonApiError);
    expect(() => parsePersonPage({ ...PAGE, items: [{ ...PERSON, email: 3 }] })).toThrow(
      PersonApiError,
    );
    expect(() => parsePersonPage({ ...PAGE, page: '0' })).toThrow(PersonApiError);
    expect(() => parsePersonPage({ ...PAGE, totalPages: -1 })).toThrow(PersonApiError);
  });
});

describe('HttpPersonApi', () => {
  it('liste les Personnes avec pagination et recherche encodée', async () => {
    const fetchImpl = vi.fn<FetchLike>().mockResolvedValue(jsonResponse(PAGE));
    const api = new HttpPersonApi('http://api.example.test', fetchImpl);

    await expect(
      api.listPersons('jeton-123', { page: 1, size: 20, search: '  dupont & co  ' }),
    ).resolves.toEqual(PAGE);

    expect(fetchImpl).toHaveBeenCalledWith(
      'http://api.example.test/api/v1/persons?page=1&size=20&search=dupont+%26+co',
      {
        method: 'GET',
        headers: {
          Accept: 'application/json',
          Authorization: 'Bearer jeton-123',
        },
      },
    );
  });

  it('omet la recherche vide et applique la pagination par défaut', async () => {
    const fetchImpl = vi
      .fn<FetchLike>()
      .mockImplementation(() => Promise.resolve(jsonResponse(PAGE)));
    const api = new HttpPersonApi('http://api.example.test', fetchImpl);

    await expect(api.listPersons('jeton-123')).resolves.toEqual(PAGE);
    await api.listPersons('jeton-123', { page: 0, size: 20, search: '   ' });

    expect(fetchImpl).toHaveBeenNthCalledWith(
      1,
      'http://api.example.test/api/v1/persons?page=0&size=20',
      {
        method: 'GET',
        headers: {
          Accept: 'application/json',
          Authorization: 'Bearer jeton-123',
        },
      },
    );
    expect(fetchImpl).toHaveBeenNthCalledWith(
      2,
      'http://api.example.test/api/v1/persons?page=0&size=20',
      {
        method: 'GET',
        headers: {
          Accept: 'application/json',
          Authorization: 'Bearer jeton-123',
        },
      },
    );
  });

  it('consulte la fiche détaillée d’une Personne', async () => {
    const fetchImpl = vi.fn<FetchLike>().mockResolvedValue(jsonResponse(PERSON));
    const api = new HttpPersonApi('http://api.example.test', fetchImpl);

    await expect(api.getPerson('jeton-123', 'id/a')).resolves.toEqual(PERSON);
    expect(fetchImpl).toHaveBeenCalledWith('http://api.example.test/api/v1/persons/id%2Fa', {
      method: 'GET',
      headers: {
        Accept: 'application/json',
        Authorization: 'Bearer jeton-123',
      },
    });
  });

  it('crée une Personne en envoyant un JSON', async () => {
    const fetchImpl = vi.fn<FetchLike>().mockResolvedValue(jsonResponse(PERSON, 201));
    const api = new HttpPersonApi('http://api.example.test', fetchImpl);
    const input = {
      lastName: 'Dupont',
      firstName: 'Marie',
      birthDate: '1990-05-12',
      email: 'marie.dupont@example.test',
      phone: '+33 6 12 34 56 78',
    };

    await expect(api.createPerson('jeton-123', input)).resolves.toEqual(PERSON);
    expect(fetchImpl).toHaveBeenCalledWith('http://api.example.test/api/v1/persons', {
      method: 'POST',
      headers: {
        Accept: 'application/json',
        Authorization: 'Bearer jeton-123',
        'Content-Type': 'application/json',
      },
      body: JSON.stringify(input),
    });
  });

  it('omet le téléphone absent du corps JSON', async () => {
    const fetchImpl = vi.fn<FetchLike>().mockResolvedValue(jsonResponse(PERSON, 201));
    const api = new HttpPersonApi('http://api.example.test', fetchImpl);

    await api.createPerson('jeton-123', {
      lastName: 'Dupont',
      firstName: 'Marie',
      birthDate: '1990-05-12',
      email: 'marie.dupont@example.test',
    });

    const init = fetchImpl.mock.calls[0]?.[1];
    expect(init?.body).toBe(
      JSON.stringify({
        lastName: 'Dupont',
        firstName: 'Marie',
        birthDate: '1990-05-12',
        email: 'marie.dupont@example.test',
      }),
    );
  });

  it('modifie les champs éditables d’une Personne', async () => {
    const updated = { ...PERSON, lastName: 'Martin', firstName: 'Claire', phone: null };
    const fetchImpl = vi.fn<FetchLike>().mockResolvedValue(jsonResponse(updated));
    const api = new HttpPersonApi('http://api.example.test', fetchImpl);

    await expect(
      api.updatePerson('jeton-123', 'id/a', {
        lastName: 'Martin',
        firstName: 'Claire',
        birthDate: '1990-05-12',
        phone: null,
      }),
    ).resolves.toEqual(updated);
    expect(fetchImpl).toHaveBeenCalledWith('http://api.example.test/api/v1/persons/id%2Fa', {
      method: 'PUT',
      headers: {
        Accept: 'application/json',
        Authorization: 'Bearer jeton-123',
        'Content-Type': 'application/json',
      },
      body: JSON.stringify({
        lastName: 'Martin',
        firstName: 'Claire',
        birthDate: '1990-05-12',
        phone: null,
      }),
    });
  });

  it('propage les erreurs métier de modification d’une Personne', async () => {
    const fetchImpl = vi.fn<FetchLike>().mockResolvedValue(
      jsonResponse(
        {
          code: 'VALIDATION_ERROR',
          message: 'La requête contient des champs invalides.',
          details: [{ field: 'lastName', code: 'REQUIRED' }],
        },
        400,
      ),
    );
    const api = new HttpPersonApi('http://api.example.test', fetchImpl);

    await expect(
      api.updatePerson('jeton-123', PERSON.id, {
        lastName: '',
        firstName: 'Claire',
        birthDate: '1990-05-12',
        phone: null,
      }),
    ).rejects.toMatchObject({
      name: 'PersonApiError',
      status: 400,
      code: 'VALIDATION_ERROR',
      details: [{ field: 'lastName', code: 'REQUIRED' }],
    });
  });

  it('demande un changement d’e-mail différé et lit l’adresse en attente', async () => {
    const pending = {
      pendingEmail: 'nouvelle@example.test',
      pendingEmailExpiresAt: '2026-12-27T10:00:00Z',
    };
    const fetchImpl = vi.fn<FetchLike>().mockResolvedValue(jsonResponse(pending, 202));
    const api = new HttpPersonApi('http://api.example.test', fetchImpl);

    await expect(
      api.requestPersonEmailChange('jeton-123', 'id/a', {
        email: 'nouvelle@example.test',
        language: 'ar',
      }),
    ).resolves.toEqual({ type: 'pending', pending });
    expect(fetchImpl).toHaveBeenCalledWith('http://api.example.test/api/v1/persons/id%2Fa/email', {
      method: 'PUT',
      headers: {
        Accept: 'application/json',
        Authorization: 'Bearer jeton-123',
        'Content-Type': 'application/json',
      },
      body: JSON.stringify({ email: 'nouvelle@example.test', language: 'ar' }),
    });
  });

  it('modifie directement l’e-mail d’une Personne sans Compte utilisateur', async () => {
    const updated = { ...PERSON, email: 'directe@example.test' };
    const fetchImpl = vi.fn<FetchLike>().mockResolvedValue(jsonResponse(updated));
    const api = new HttpPersonApi('http://api.example.test', fetchImpl);

    await expect(
      api.requestPersonEmailChange('jeton-123', PERSON.id, {
        email: 'directe@example.test',
        language: 'fr',
      }),
    ).resolves.toEqual({ type: 'updated', person: updated });
  });

  it('traite une adresse inchangée comme un no-op sans contenu', async () => {
    const fetchImpl = vi.fn<FetchLike>().mockResolvedValue(new Response(null, { status: 204 }));
    const api = new HttpPersonApi('http://api.example.test', fetchImpl);

    await expect(
      api.requestPersonEmailChange('jeton-123', PERSON.id, {
        email: PERSON.email,
        language: 'fr',
      }),
    ).resolves.toEqual({ type: 'unchanged' });
  });

  it('annule une demande de changement d’e-mail', async () => {
    const fetchImpl = vi.fn<FetchLike>().mockResolvedValue(new Response(null, { status: 204 }));
    const api = new HttpPersonApi('http://api.example.test', fetchImpl);

    await expect(api.cancelPersonEmailChange('jeton-123', 'id/a')).resolves.toBeUndefined();
    expect(fetchImpl).toHaveBeenCalledWith('http://api.example.test/api/v1/persons/id%2Fa/email', {
      method: 'DELETE',
      headers: {
        Accept: 'application/json',
        Authorization: 'Bearer jeton-123',
      },
    });
  });

  it('propage les erreurs métier de changement d’e-mail', async () => {
    const fetchImpl = vi.fn<FetchLike>().mockResolvedValue(
      jsonResponse(
        {
          code: 'PERSON_EMAIL_ALREADY_EXISTS',
          message: 'Une Personne utilise déjà cet e-mail.',
          details: [],
        },
        409,
      ),
    );
    const api = new HttpPersonApi('http://api.example.test', fetchImpl);

    await expect(
      api.requestPersonEmailChange('jeton-123', PERSON.id, {
        email: 'prise@example.test',
        language: 'fr',
      }),
    ).rejects.toMatchObject({
      name: 'PersonApiError',
      status: 409,
      code: 'PERSON_EMAIL_ALREADY_EXISTS',
      details: [],
    });
  });

  it('anonymise une Personne sur demande RGPD', async () => {
    const anonymized = {
      ...PERSON,
      lastName: 'Anonymisé',
      firstName: 'Anonymisé',
      birthDate: '1900-01-01',
      email: 'anonyme-123@anonyme.invalid',
      phone: null,
    };
    const fetchImpl = vi.fn<FetchLike>().mockResolvedValue(jsonResponse(anonymized));
    const api = new HttpPersonApi('http://api.example.test', fetchImpl);

    await expect(api.anonymizePerson('jeton-123', 'id/a')).resolves.toEqual(anonymized);
    expect(fetchImpl).toHaveBeenCalledWith(
      'http://api.example.test/api/v1/persons/id%2Fa/anonymize',
      {
        method: 'POST',
        headers: {
          Accept: 'application/json',
          Authorization: 'Bearer jeton-123',
        },
      },
    );
  });

  it('expose le code stable, le statut et les détails des erreurs métier', async () => {
    const fetchImpl = vi
      .fn<FetchLike>()
      .mockResolvedValueOnce(
        jsonResponse(
          {
            code: 'VALIDATION_ERROR',
            message: 'La requête contient des champs invalides.',
            details: [{ field: 'email', code: 'INVALID_EMAIL' }],
          },
          400,
        ),
      )
      .mockResolvedValueOnce(
        jsonResponse(
          {
            code: 'PERSON_EMAIL_ALREADY_EXISTS',
            message: 'Une Personne avec cet e-mail existe déjà.',
            details: [],
          },
          409,
        ),
      );
    const api = new HttpPersonApi('http://api.example.test', fetchImpl);

    await expect(
      api.createPerson('jeton', {
        lastName: 'Dupont',
        firstName: 'Marie',
        birthDate: '1990-05-12',
        email: 'invalide',
      }),
    ).rejects.toMatchObject({
      name: 'PersonApiError',
      status: 400,
      code: 'VALIDATION_ERROR',
      details: [{ field: 'email', code: 'INVALID_EMAIL' }],
    });

    await expect(api.getPerson('jeton', PERSON.id)).rejects.toMatchObject({
      name: 'PersonApiError',
      status: 409,
      code: 'PERSON_EMAIL_ALREADY_EXISTS',
      details: [],
    });
  });

  it('gère une réponse d’erreur sans corps JSON et une réponse illisible', async () => {
    const fetchImpl = vi
      .fn<FetchLike>()
      .mockResolvedValueOnce(new Response('', { status: 403, statusText: 'Forbidden' }))
      .mockResolvedValueOnce(jsonResponse({ items: 'invalide' }));
    const api = new HttpPersonApi('http://api.example.test', fetchImpl);

    await expect(api.listPersons('jeton')).rejects.toMatchObject({
      name: 'PersonApiError',
      status: 403,
      code: null,
    });
    await expect(api.listPersons('jeton')).rejects.toMatchObject({
      name: 'PersonApiError',
      status: null,
      code: null,
    });
  });

  it('utilise fetch global par défaut', async () => {
    const fetchMock = vi.fn<FetchLike>().mockResolvedValue(jsonResponse(PERSON));
    vi.stubGlobal('fetch', fetchMock);

    const api = new HttpPersonApi('http://api.example.test');
    await expect(api.getPerson('jeton', PERSON.id)).resolves.toEqual(PERSON);
    expect(fetchMock).toHaveBeenCalledOnce();
    vi.unstubAllGlobals();
  });
});
