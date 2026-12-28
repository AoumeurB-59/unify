import { describe, expect, it, vi } from 'vitest';
import {
  AuditApiError,
  HttpAuditApi,
  parseAuditEntry,
  parseAuditEntryPage,
  type AuditEntry,
  type AuditEntryPage,
  type FetchLike,
} from './audit';

const VALID_ENTRY: AuditEntry = {
  id: '00000000-0000-0000-0000-000000000001',
  sequence: 1,
  occurredAt: '2026-12-21T10:15:30.123456Z',
  actor: 'system',
  actorFirstName: null,
  actorLastName: null,
  eventType: 'FIRST_ADMINISTRATOR_BOOTSTRAPPED',
  personPseudonym: '15b683fb496a5d2b5f34824686c1e656446d716a2029b66a707e9ffefad52a37',
  personFirstName: 'Amina',
  personLastName: 'Demo',
  correlationId: '4bf92f3577b34da6a3ce929d0e0e4736',
  details: { reason: 'BOOTSTRAP' },
  previousHash: null,
  hash: '422fdaed1e3056a773f04eb9d6dd396077af40c8dfb8bd06630a7023d2bf5502',
};

const VALID_PAGE: AuditEntryPage = {
  items: [VALID_ENTRY],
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

describe('parseAuditEntry', () => {
  it('lit une écriture d’audit valide', () => {
    expect(parseAuditEntry(VALID_ENTRY)).toEqual(VALID_ENTRY);
  });

  it('accepte une cible pseudonymisée absente et un premier hachage précédent absent', () => {
    const entry = { ...VALID_ENTRY, personPseudonym: null, previousHash: null };
    expect(parseAuditEntry(entry)).toEqual(entry);
  });

  it('accepte des noms d’acteur et de Personne cible absents', () => {
    const entry = {
      ...VALID_ENTRY,
      actorFirstName: null,
      actorLastName: null,
      personFirstName: null,
      personLastName: null,
    };
    expect(parseAuditEntry(entry)).toEqual(entry);
  });

  it('lit le nom de l’acteur lorsqu’il est rattaché à un Compte utilisateur', () => {
    const entry = {
      ...VALID_ENTRY,
      actor: 'subject-admin',
      actorFirstName: 'Marie',
      actorLastName: 'Dupont',
    };
    expect(parseAuditEntry(entry)).toEqual(entry);
  });

  it('lit les événements d’audit des polices du design system', () => {
    for (const eventType of [
      'DESIGN_SYSTEM_FONT_UPLOADED',
      'DESIGN_SYSTEM_FONT_DELETED',
    ] as const) {
      const entry = {
        ...VALID_ENTRY,
        eventType,
        details: { fontKey: 'manrope', label: 'Manrope', category: 'latin' },
      };
      expect(parseAuditEntry(entry)).toEqual(entry);
    }
  });

  it('rejette une réponse qui n’est pas un objet', () => {
    expect(() => parseAuditEntry(null)).toThrow(AuditApiError);
    expect(() => parseAuditEntry('entrée')).toThrow(AuditApiError);
  });

  it('rejette un type d’événement inconnu ou un numéro de séquence invalide', () => {
    expect(() => parseAuditEntry({ ...VALID_ENTRY, eventType: 'INCONNU' })).toThrow(AuditApiError);
    expect(() => parseAuditEntry({ ...VALID_ENTRY, sequence: 0 })).toThrow(AuditApiError);
    expect(() => parseAuditEntry({ ...VALID_ENTRY, sequence: 1.5 })).toThrow(AuditApiError);
  });

  it('rejette des champs obligatoires mal typés', () => {
    expect(() => parseAuditEntry({ ...VALID_ENTRY, actor: 42 })).toThrow(AuditApiError);
    expect(() => parseAuditEntry({ ...VALID_ENTRY, actorFirstName: 42 })).toThrow(AuditApiError);
    expect(() => parseAuditEntry({ ...VALID_ENTRY, actorLastName: 42 })).toThrow(AuditApiError);
    expect(() => parseAuditEntry({ ...VALID_ENTRY, personFirstName: 42 })).toThrow(AuditApiError);
    expect(() => parseAuditEntry({ ...VALID_ENTRY, personLastName: 42 })).toThrow(AuditApiError);
    expect(() => parseAuditEntry({ ...VALID_ENTRY, personPseudonym: 42 })).toThrow(AuditApiError);
    expect(() => parseAuditEntry({ ...VALID_ENTRY, previousHash: 42 })).toThrow(AuditApiError);
    expect(() => parseAuditEntry({ ...VALID_ENTRY, hash: null })).toThrow(AuditApiError);
    expect(() => parseAuditEntry({ ...VALID_ENTRY, details: ['x'] })).toThrow(AuditApiError);
    expect(() => parseAuditEntry({ ...VALID_ENTRY, details: { reason: 42 } })).toThrow(
      AuditApiError,
    );
  });
});

describe('parseAuditEntryPage', () => {
  it('lit une page d’écritures valide', () => {
    expect(parseAuditEntryPage(VALID_PAGE)).toEqual(VALID_PAGE);
  });

  it('rejette une page dont les items ou les compteurs sont invalides', () => {
    expect(() => parseAuditEntryPage({ ...VALID_PAGE, items: {} })).toThrow(AuditApiError);
    expect(() => parseAuditEntryPage({ ...VALID_PAGE, page: -1 })).toThrow(AuditApiError);
    expect(() => parseAuditEntryPage({ ...VALID_PAGE, totalPages: '1' })).toThrow(AuditApiError);
    expect(() => parseAuditEntryPage({ ...VALID_PAGE, items: [{ id: 'x' }] })).toThrow(
      AuditApiError,
    );
  });
});

describe('HttpAuditApi', () => {
  it('appelle GET /api/v1/audit-log avec le jeton et les paramètres par défaut', async () => {
    const fetchImpl = vi.fn<FetchLike>().mockResolvedValue(jsonResponse(VALID_PAGE));
    const api = new HttpAuditApi('http://api.example.test/', fetchImpl);

    await expect(api.listAuditEntries('jeton-123')).resolves.toEqual(VALID_PAGE);
    expect(fetchImpl).toHaveBeenCalledWith(
      'http://api.example.test/api/v1/audit-log?page=0&size=20',
      {
        method: 'GET',
        headers: {
          Accept: 'application/json',
          Authorization: 'Bearer jeton-123',
        },
      },
    );
  });

  it('transmet les filtres de période, type d’événement, Personne et recherche', async () => {
    const fetchImpl = vi.fn<FetchLike>().mockResolvedValue(jsonResponse(VALID_PAGE));
    const api = new HttpAuditApi('http://api.example.test', fetchImpl);

    await api.listAuditEntries('jeton-123', {
      page: 2,
      size: 50,
      from: '2026-12-20T23:00:00.000Z',
      to: '2026-12-22T23:00:00.000Z',
      eventType: 'ACCESS_DENIED',
      personId: '00000000-0000-0000-0000-000000000010',
      search: 'Paul Martin',
    });

    expect(fetchImpl).toHaveBeenCalledWith(
      'http://api.example.test/api/v1/audit-log?page=2&size=50' +
        '&from=2026-12-20T23%3A00%3A00.000Z&to=2026-12-22T23%3A00%3A00.000Z' +
        '&eventType=ACCESS_DENIED&personId=00000000-0000-0000-0000-000000000010' +
        '&search=Paul+Martin',
      {
        method: 'GET',
        headers: {
          Accept: 'application/json',
          Authorization: 'Bearer jeton-123',
        },
      },
    );
  });

  it('signale l’erreur HTTP avec son code stable et ses détails', async () => {
    const fetchImpl = vi.fn<FetchLike>().mockResolvedValue(
      jsonResponse(
        {
          code: 'VALIDATION_ERROR',
          message: 'La requête contient des champs invalides.',
          details: [{ field: 'period', code: 'INVALID_PERIOD' }],
        },
        400,
      ),
    );
    const api = new HttpAuditApi('http://api.example.test', fetchImpl);

    await expect(api.listAuditEntries('jeton')).rejects.toMatchObject({
      name: 'AuditApiError',
      status: 400,
      code: 'VALIDATION_ERROR',
      details: [{ field: 'period', code: 'INVALID_PERIOD' }],
    });
  });

  it('signale une erreur sans corps JSON lisible', async () => {
    const fetchImpl = vi
      .fn<FetchLike>()
      .mockResolvedValue(new Response('', { status: 403, statusText: 'Forbidden' }));
    const api = new HttpAuditApi('http://api.example.test', fetchImpl);

    await expect(api.listAuditEntries('jeton')).rejects.toMatchObject({
      status: 403,
      code: null,
    });
  });

  it('signale une réponse illisible', async () => {
    const fetchImpl = vi.fn<FetchLike>().mockResolvedValue(jsonResponse({ items: [] }));
    const api = new HttpAuditApi('http://api.example.test', fetchImpl);

    await expect(api.listAuditEntries('jeton')).rejects.toBeInstanceOf(AuditApiError);
  });

  it('utilise fetch global par défaut', async () => {
    const fetchMock = vi.fn<FetchLike>().mockResolvedValue(jsonResponse(VALID_PAGE));
    vi.stubGlobal('fetch', fetchMock);

    const api = new HttpAuditApi('http://api.example.test');
    await expect(api.listAuditEntries('jeton')).resolves.toEqual(VALID_PAGE);
    expect(fetchMock).toHaveBeenCalledOnce();
    vi.unstubAllGlobals();
  });
});
