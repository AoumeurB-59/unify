import userEvent from '@testing-library/user-event';
import { act, fireEvent, render, screen, within } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import {
  AuditApiError,
  type AuditApi,
  type AuditEntryPage,
  type AuditSearchParams,
} from '../api/audit';
import { LANGUAGE_STORAGE_KEY } from '../i18n/translations';
import { PreferencesProvider } from '../preferences/PreferencesProvider';
import { makeAuditApi, makeAuditEntry, makeAuditEntryPage } from '../test/fixtures';
import { AuditLogPage } from './AuditLogPage';

const ACCESS_TOKEN = 'jeton-test';

interface RenderOptions {
  api?: AuditApi;
  language?: 'fr' | 'ar';
}

function renderAudit({ api = makeAuditApi(), language = 'fr' }: RenderOptions = {}) {
  window.localStorage.setItem(LANGUAGE_STORAGE_KEY, language);
  render(
    <PreferencesProvider>
      <AuditLogPage auditApi={api} accessToken={ACCESS_TOKEN} />
    </PreferencesProvider>,
  );
  return { api };
}

beforeEach(() => {
  window.localStorage.clear();
});

afterEach(() => {
  vi.restoreAllMocks();
});

describe('AuditLogPage en français', () => {
  it('affiche l’état de chargement puis les écritures avec acteur, date, type et cible pseudonymisée', async () => {
    let resolvePage: (page: AuditEntryPage) => void = () => undefined;
    const pending = new Promise<AuditEntryPage>((resolve) => {
      resolvePage = resolve;
    });
    const listAuditEntries = vi.fn<AuditApi['listAuditEntries']>().mockReturnValue(pending);
    renderAudit({ api: makeAuditApi({ listAuditEntries }) });

    expect(screen.getByRole('heading', { level: 2, name: 'Journal d’audit' })).toBeInTheDocument();
    const loadingStatus = screen.getByRole('status');
    expect(loadingStatus).toHaveTextContent('Chargement du journal d’audit…');
    expect(loadingStatus).toHaveAccessibleName('Chargement du journal d’audit…');
    expect(loadingStatus).toHaveAttribute('aria-busy', 'true');
    expect(listAuditEntries).toHaveBeenCalledWith(ACCESS_TOKEN, { page: 0, size: 20 });

    await act(async () => {
      resolvePage(
        makeAuditEntryPage({
          items: [
            makeAuditEntry({
              id: 'entree-1',
              sequence: 2,
              occurredAt: '2026-12-21T10:15:30.000Z',
              actor: 'system',
              eventType: 'FIRST_ADMINISTRATOR_BOOTSTRAPPED',
              personPseudonym: '15b683fb496a5d2b5f34824686c1e656446d716a2029b66a707e9ffefad52a37',
              personFirstName: 'Amina',
              personLastName: 'Demo',
            }),
            makeAuditEntry({
              id: 'entree-2',
              sequence: 1,
              occurredAt: '2026-12-20T23:30:00.000Z',
              actor: 'subject-admin',
              actorFirstName: 'Marie',
              actorLastName: 'Dupont',
              eventType: 'ACCESS_DENIED',
              personPseudonym: null,
            }),
          ],
          totalElements: 2,
        }),
      );
      await pending;
    });

    const table = await screen.findByRole('table', { name: 'Écritures du journal d’audit' });
    for (const column of ['Date', 'Acteur', 'Type d’événement', 'Cible']) {
      expect(within(table).getByRole('columnheader', { name: column })).toBeInTheDocument();
    }
    const bootstrapRow = within(table).getByRole('row', {
      name: /Premier administrateur initialisé/,
    });
    expect(within(bootstrapRow).getByText('21/12/2026 11:15')).toBeInTheDocument();
    expect(within(bootstrapRow).getByText('system')).toBeInTheDocument();
    expect(within(bootstrapRow).getByText('Premier administrateur initialisé')).toBeInTheDocument();
    expect(within(bootstrapRow).getByText('Amina Demo')).toBeInTheDocument();
    expect(
      within(table).queryByText('15b683fb496a5d2b5f34824686c1e656446d716a2029b66a707e9ffefad52a37'),
    ).not.toBeInTheDocument();

    const deniedRow = within(table).getByRole('row', { name: /Accès refusé/ });
    expect(within(deniedRow).getByText('21/12/2026 00:30')).toBeInTheDocument();
    expect(within(deniedRow).getByText('Marie Dupont')).toBeInTheDocument();
    expect(within(table).queryByText('subject-admin')).not.toBeInTheDocument();
    expect(within(deniedRow).getByText('Non renseignée')).toBeInTheDocument();
    expect(screen.getByText('Page 1 sur 1 — 2 écritures')).toBeInTheDocument();
  }, 15_000);

  it('affiche un acteur inconnu et un nom anonymisé sans le répéter', async () => {
    const listAuditEntries = vi.fn<AuditApi['listAuditEntries']>().mockResolvedValue(
      makeAuditEntryPage({
        items: [
          makeAuditEntry({
            id: 'entree-supprimee',
            actor: 'subject-supprime',
            actorFirstName: null,
            actorLastName: null,
            eventType: 'ACCOUNT_CREATED',
          }),
          makeAuditEntry({
            id: 'entree-anonymisee',
            actor: 'subject-anonyme',
            actorFirstName: 'Anonymisé',
            actorLastName: 'Anonymisé',
            eventType: 'ACCESS_DENIED',
          }),
        ],
        totalElements: 2,
      }),
    );
    renderAudit({ api: makeAuditApi({ listAuditEntries }) });

    const table = await screen.findByRole('table', { name: 'Écritures du journal d’audit' });
    expect(within(table).getByText('Acteur inconnu')).toBeInTheDocument();
    expect(within(table).getByText('Anonymisé')).toBeInTheDocument();
    expect(within(table).queryByText('Anonymisé Anonymisé')).not.toBeInTheDocument();
    expect(within(table).queryByText('subject-supprime')).not.toBeInTheDocument();
  }, 15_000);

  it('affiche le nom de la Personne cible, inconnue, anonymisée ou non renseignée', async () => {
    const listAuditEntries = vi.fn<AuditApi['listAuditEntries']>().mockResolvedValue(
      makeAuditEntryPage({
        items: [
          makeAuditEntry({
            id: 'cible-nom',
            eventType: 'ACCOUNT_CREATED',
            personPseudonym: 'pseudonyme-cible',
            personFirstName: 'Amina',
            personLastName: 'Demo',
          }),
          makeAuditEntry({
            id: 'cible-inconnue',
            sequence: 2,
            eventType: 'INVITATION_SENT',
            personPseudonym: 'pseudonyme-inconnu',
            personFirstName: null,
            personLastName: null,
          }),
          makeAuditEntry({
            id: 'cible-anonyme',
            sequence: 3,
            eventType: 'PERSON_ANONYMIZED',
            personPseudonym: 'pseudonyme-anonyme',
            personFirstName: 'Anonymisé',
            personLastName: 'Anonymisé',
          }),
          makeAuditEntry({
            id: 'cible-absente',
            sequence: 4,
            eventType: 'ACCESS_DENIED',
            personPseudonym: null,
            personFirstName: null,
            personLastName: null,
          }),
        ],
        totalElements: 4,
      }),
    );
    renderAudit({ api: makeAuditApi({ listAuditEntries }) });

    const table = await screen.findByRole('table', { name: 'Écritures du journal d’audit' });
    expect(within(table).getByText('Amina Demo')).toBeInTheDocument();
    expect(within(table).getByText('Personne inconnue')).toBeInTheDocument();
    expect(within(table).getByText('Anonymisé')).toBeInTheDocument();
    expect(within(table).queryByText('Anonymisé Anonymisé')).not.toBeInTheDocument();
    expect(within(table).getByText('Non renseignée')).toBeInTheDocument();
    expect(within(table).queryByText('pseudonyme-cible')).not.toBeInTheDocument();
    expect(within(table).queryByText('pseudonyme-inconnu')).not.toBeInTheDocument();
  }, 15_000);

  it('filtre par période, type d’événement et recherche de Personne puis réinitialise', async () => {
    const user = userEvent.setup();
    const listAuditEntries = vi
      .fn<AuditApi['listAuditEntries']>()
      .mockImplementation((_, params?: AuditSearchParams) =>
        Promise.resolve(
          params?.eventType === 'ACCESS_DENIED'
            ? makeAuditEntryPage({
                items: [
                  makeAuditEntry({
                    id: 'filtre-1',
                    actor: 'subject-filtre',
                    actorFirstName: 'Paul',
                    actorLastName: 'Martin',
                    eventType: 'ACCESS_DENIED',
                    occurredAt: '2026-12-21T09:00:00.000Z',
                  }),
                ],
              })
            : makeAuditEntryPage(),
        ),
      );
    renderAudit({ api: makeAuditApi({ listAuditEntries }) });
    await screen.findByRole('table', { name: 'Écritures du journal d’audit' });

    fireEvent.change(screen.getByLabelText('Du'), { target: { value: '2026-12-21' } });
    fireEvent.change(screen.getByLabelText('Au'), { target: { value: '2026-12-22' } });
    await user.selectOptions(screen.getByLabelText('Type d’événement'), 'ACCESS_DENIED');
    fireEvent.change(screen.getByLabelText('Personne (acteur ou cible)'), {
      target: { value: '  Paul Martin  ' },
    });
    await user.click(screen.getByRole('button', { name: 'Filtrer' }));

    expect(await screen.findByText('Paul Martin')).toBeInTheDocument();
    expect(listAuditEntries).toHaveBeenLastCalledWith(ACCESS_TOKEN, {
      page: 0,
      size: 20,
      from: '2026-12-20T23:00:00.000Z',
      to: '2026-12-22T23:00:00.000Z',
      eventType: 'ACCESS_DENIED',
      search: 'Paul Martin',
    });

    await user.click(screen.getByRole('button', { name: 'Réinitialiser' }));

    expect(screen.getByLabelText('Du')).toHaveValue('');
    expect(screen.getByLabelText('Au')).toHaveValue('');
    expect(screen.getByLabelText('Type d’événement')).toHaveValue('');
    expect(screen.getByLabelText('Personne (acteur ou cible)')).toHaveValue('');
    expect(await screen.findByText('system')).toBeInTheDocument();
    expect(listAuditEntries).toHaveBeenLastCalledWith(ACCESS_TOKEN, { page: 0, size: 20 });
  }, 15_000);

  it('affiche le placeholder court et l’aide de recherche dans une info-bulle', async () => {
    renderAudit();
    await screen.findByRole('table', { name: 'Écritures du journal d’audit' });

    const input = screen.getByLabelText('Personne (acteur ou cible)');
    expect(input).toHaveAttribute('placeholder', 'Nom, prénom, UUID');
    const help = screen.getByRole('button', { name: 'Aide sur la recherche de Personne' });
    fireEvent.focus(help);

    expect(await screen.findByRole('tooltip')).toHaveTextContent(
      'Recherche par nom, prénom ou identifiant UUID de la Personne actrice ou cible.',
    );
  }, 15_000);

  it('refuse une période inversée sans appeler l’API', async () => {
    const user = userEvent.setup();
    const listAuditEntries = vi
      .fn<AuditApi['listAuditEntries']>()
      .mockResolvedValue(makeAuditEntryPage());
    renderAudit({ api: makeAuditApi({ listAuditEntries }) });
    await screen.findByRole('table', { name: 'Écritures du journal d’audit' });
    expect(listAuditEntries).toHaveBeenCalledTimes(1);

    fireEvent.change(screen.getByLabelText('Du'), { target: { value: '2026-12-22' } });
    fireEvent.change(screen.getByLabelText('Au'), { target: { value: '2026-12-21' } });
    await user.click(screen.getByRole('button', { name: 'Filtrer' }));

    expect(
      await screen.findByText('La date de début doit précéder ou être égale à la date de fin.'),
    ).toBeInTheDocument();
    expect(screen.getByLabelText('Du')).toHaveAttribute('aria-invalid', 'true');
    expect(listAuditEntries).toHaveBeenCalledTimes(1);
  }, 15_000);

  it('pagine les écritures du journal d’audit', async () => {
    const user = userEvent.setup();
    const firstPage = makeAuditEntryPage({
      items: [makeAuditEntry({ id: 'entree-1', actor: 'system' })],
      page: 0,
      totalElements: 2,
      totalPages: 2,
    });
    const secondPage = makeAuditEntryPage({
      items: [
        makeAuditEntry({
          id: 'entree-2',
          sequence: 2,
          actor: 'subject-second',
          actorFirstName: 'Claire',
          actorLastName: 'Durand',
          occurredAt: '2026-12-22T10:00:00.000Z',
        }),
      ],
      page: 1,
      totalElements: 2,
      totalPages: 2,
    });
    const listAuditEntries = vi
      .fn<AuditApi['listAuditEntries']>()
      .mockImplementation((_, params?: AuditSearchParams) =>
        Promise.resolve(params?.page === 1 ? secondPage : firstPage),
      );
    renderAudit({ api: makeAuditApi({ listAuditEntries }) });

    const firstTable = await screen.findByRole('table', {
      name: 'Écritures du journal d’audit',
    });
    expect(within(firstTable).getByText('system')).toBeInTheDocument();
    expect(screen.getByText('Page 1 sur 2 — 2 écritures')).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Page précédente' })).toBeDisabled();

    await user.click(screen.getByRole('button', { name: 'Page suivante' }));

    expect(await screen.findByText('Claire Durand')).toBeInTheDocument();
    expect(listAuditEntries).toHaveBeenLastCalledWith(ACCESS_TOKEN, { page: 1, size: 20 });
    expect(screen.getByText('Page 2 sur 2 — 2 écritures')).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Page suivante' })).toBeDisabled();

    await user.click(screen.getByRole('button', { name: 'Page précédente' }));

    expect(await screen.findByText('system')).toBeInTheDocument();
    expect(listAuditEntries).toHaveBeenLastCalledWith(ACCESS_TOKEN, { page: 0, size: 20 });
  }, 15_000);

  it('signale un journal vide', async () => {
    const listAuditEntries = vi
      .fn<AuditApi['listAuditEntries']>()
      .mockResolvedValue(makeAuditEntryPage({ items: [], totalElements: 0, totalPages: 0 }));
    renderAudit({ api: makeAuditApi({ listAuditEntries }) });

    expect(
      await screen.findByText('Aucune écriture d’audit pour ces critères.'),
    ).toBeInTheDocument();
    expect(
      screen.queryByRole('table', { name: 'Écritures du journal d’audit' }),
    ).not.toBeInTheDocument();
  });

  it('affiche un accès refusé sans nouvel essai sur une réponse 403 de l’API', async () => {
    const listAuditEntries = vi
      .fn<AuditApi['listAuditEntries']>()
      .mockRejectedValue(new AuditApiError(403, 'ACCESS_DENIED'));
    renderAudit({ api: makeAuditApi({ listAuditEntries }) });

    expect(await screen.findByRole('alert')).toHaveTextContent(
      'Accès refusé. Le journal d’audit est réservé aux administrateurs.',
    );
    expect(screen.queryByRole('button', { name: 'Réessayer' })).not.toBeInTheDocument();
    expect(
      screen.queryByRole('table', { name: 'Écritures du journal d’audit' }),
    ).not.toBeInTheDocument();
  });

  it('signale une période refusée par l’API sans proposer de nouvel essai', async () => {
    const listAuditEntries = vi
      .fn<AuditApi['listAuditEntries']>()
      .mockRejectedValue(
        new AuditApiError(400, 'VALIDATION_ERROR', [{ field: 'period', code: 'INVALID_PERIOD' }]),
      );
    renderAudit({ api: makeAuditApi({ listAuditEntries }) });

    expect(await screen.findByRole('alert')).toHaveTextContent(
      'La date de début doit précéder ou être égale à la date de fin.',
    );
    expect(screen.queryByRole('button', { name: 'Réessayer' })).not.toBeInTheDocument();
  });

  it('propose de réessayer après une erreur passagère', async () => {
    const user = userEvent.setup();
    const listAuditEntries = vi
      .fn<AuditApi['listAuditEntries']>()
      .mockRejectedValueOnce(new Error('réseau'))
      .mockResolvedValueOnce(makeAuditEntryPage());
    renderAudit({ api: makeAuditApi({ listAuditEntries }) });

    expect(await screen.findByRole('alert')).toHaveTextContent(
      'Impossible de charger le journal d’audit.',
    );
    await user.click(screen.getByRole('button', { name: 'Réessayer' }));

    expect(
      await screen.findByRole('table', { name: 'Écritures du journal d’audit' }),
    ).toBeInTheDocument();
    expect(listAuditEntries).toHaveBeenCalledTimes(2);
  }, 15_000);
});

describe('AuditLogPage en arabe', () => {
  it('affiche les libellés arabes en RTL, traduit les types d’événement et garde les formats français', async () => {
    renderAudit({
      language: 'ar',
      api: makeAuditApi({
        listAuditEntries: vi.fn<AuditApi['listAuditEntries']>().mockResolvedValue(
          makeAuditEntryPage({
            items: [
              makeAuditEntry({
                id: 'entree-ar',
                occurredAt: '2026-12-21T10:15:30.000Z',
                actor: 'system',
                eventType: 'ACCESS_DENIED',
                personPseudonym: 'pseudonyme-lisible',
                personFirstName: 'Salma',
                personLastName: 'Ali',
              }),
              makeAuditEntry({
                id: 'entree-ar-nom',
                sequence: 2,
                occurredAt: '2026-12-21T11:15:30.000Z',
                actor: 'subject-ar',
                actorFirstName: 'Amina',
                actorLastName: 'Demo',
                eventType: 'ACCOUNT_CREATED',
                personPseudonym: null,
              }),
            ],
            totalElements: 2,
          }),
        ),
      }),
    });

    expect(
      await screen.findByRole('heading', { level: 2, name: 'سجل التدقيق' }),
    ).toBeInTheDocument();
    expect(document.documentElement.lang).toBe('ar');
    expect(document.documentElement.dir).toBe('rtl');
    expect(document.documentElement.style.getPropertyValue('--font-family-base')).toContain(
      'Noto Sans Arabic',
    );
    expect(screen.getByLabelText('من')).toBeInTheDocument();
    expect(screen.getByLabelText('إلى')).toBeInTheDocument();
    expect(screen.getByLabelText('نوع الحدث')).toBeInTheDocument();
    expect(screen.getByLabelText('الشخص (المنفّذ أو الهدف)')).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'تصفية' })).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'إعادة تعيين' })).toBeInTheDocument();

    const table = await screen.findByRole('table', { name: 'قيود سجل التدقيق' });
    for (const column of ['التاريخ', 'المنفّذ', 'نوع الحدث', 'الهدف']) {
      expect(within(table).getByRole('columnheader', { name: column })).toBeInTheDocument();
    }
    const row = within(table).getByRole('row', { name: /رفض الوصول/ });
    expect(within(row).getByText('21/12/2026 11:15')).toBeInTheDocument();
    expect(within(row).getByText('system')).toBeInTheDocument();
    expect(within(row).getByText('Salma Ali')).toBeInTheDocument();
    expect(within(table).queryByText('pseudonyme-lisible')).not.toBeInTheDocument();
    expect(within(table).getByText('Amina Demo')).toBeInTheDocument();
    expect(screen.getByText('الصفحة 1 من 1 — 2 قيود')).toBeInTheDocument();
  });
});
