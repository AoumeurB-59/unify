import userEvent from '@testing-library/user-event';
import { render, screen, waitFor } from '@testing-library/react';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { PersonApiError, type PersonApi } from '../api/persons';
import { LANGUAGE_STORAGE_KEY } from '../i18n/translations';
import { PreferencesProvider } from '../preferences/PreferencesProvider';
import { TEST_PERSON, makePerson, makePersonApi } from '../test/fixtures';
import { PersonAnonymizeSection } from './PersonAnonymizeSection';

const ACCESS_TOKEN = 'jeton-test';
const PERSON_ID = TEST_PERSON.id;

interface RenderOptions {
  api?: PersonApi;
  language?: 'fr' | 'ar';
  onAnonymized?: (person: ReturnType<typeof makePerson>) => void;
}

function renderSection({
  api = makePersonApi(),
  language = 'fr',
  onAnonymized = vi.fn<(person: ReturnType<typeof makePerson>) => void>(),
}: RenderOptions = {}) {
  window.localStorage.setItem(LANGUAGE_STORAGE_KEY, language);
  render(
    <PreferencesProvider>
      <PersonAnonymizeSection
        personApi={api}
        accessToken={ACCESS_TOKEN}
        personId={PERSON_ID}
        onAnonymized={onAnonymized}
      />
    </PreferencesProvider>,
  );
  return { api, onAnonymized };
}

beforeEach(() => {
  window.localStorage.clear();
});

describe('PersonAnonymizeSection en français', () => {
  it('anonymise la Personne après confirmation et signale le succès', async () => {
    const user = userEvent.setup();
    const anonymized = makePerson({
      lastName: 'Anonymisé',
      firstName: 'Anonymisé',
      birthDate: '1900-01-01',
      email: 'anonyme-123@anonyme.invalid',
      phone: null,
    });
    const anonymizePerson = vi.fn<PersonApi['anonymizePerson']>().mockResolvedValue(anonymized);
    const { onAnonymized } = renderSection({ api: makePersonApi({ anonymizePerson }) });

    expect(
      screen.getByRole('heading', { level: 3, name: 'Anonymisation RGPD' }),
    ).toBeInTheDocument();
    expect(screen.getByText(/Remplace irréversiblement/)).toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: 'Anonymiser la Personne (RGPD)' }));
    const dialog = screen.getByRole('dialog', { name: 'Confirmer l’anonymisation RGPD' });
    expect(dialog).toHaveTextContent(
      'Anonymiser irréversiblement les données personnelles de cette Personne ? Aucune réidentification ne sera possible.',
    );

    await user.click(screen.getByRole('button', { name: 'Annuler' }));
    expect(anonymizePerson).not.toHaveBeenCalled();

    await user.click(screen.getByRole('button', { name: 'Anonymiser la Personne (RGPD)' }));
    await user.click(screen.getByRole('button', { name: 'Confirmer' }));

    await waitFor(() => {
      expect(anonymizePerson).toHaveBeenCalledWith(ACCESS_TOKEN, PERSON_ID);
    });
    expect(onAnonymized).toHaveBeenCalledWith(anonymized);
    expect(await screen.findByRole('status')).toHaveTextContent('Personne anonymisée.');
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
    expect(
      screen.queryByRole('button', { name: 'Anonymiser la Personne (RGPD)' }),
    ).not.toBeInTheDocument();
  });

  it('affiche une erreur métier localisée et permet de réessayer', async () => {
    const user = userEvent.setup();
    const anonymizePerson = vi
      .fn<PersonApi['anonymizePerson']>()
      .mockRejectedValueOnce(new PersonApiError(503, 'IDENTITY_PROVIDER_UNAVAILABLE'))
      .mockResolvedValueOnce(
        makePerson({
          lastName: 'Anonymisé',
          firstName: 'Anonymisé',
          birthDate: '1900-01-01',
          email: 'anonyme-123@anonyme.invalid',
          phone: null,
        }),
      );
    const { onAnonymized } = renderSection({ api: makePersonApi({ anonymizePerson }) });

    await user.click(screen.getByRole('button', { name: 'Anonymiser la Personne (RGPD)' }));
    await user.click(screen.getByRole('button', { name: 'Confirmer' }));

    expect(await screen.findByRole('alert')).toHaveTextContent(
      'Le fournisseur d’identité est indisponible ; la demande n’a pas pu être traitée.',
    );
    expect(onAnonymized).not.toHaveBeenCalled();
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: 'Anonymiser la Personne (RGPD)' }));
    await user.click(screen.getByRole('button', { name: 'Confirmer' }));

    await waitFor(() => {
      expect(onAnonymized).toHaveBeenCalledOnce();
    });
    expect(await screen.findByRole('status')).toHaveTextContent('Personne anonymisée.');
    expect(screen.queryByRole('alert')).not.toBeInTheDocument();
  });
});

describe('PersonAnonymizeSection en arabe', () => {
  it('affiche les libellés arabes en RTL et gère l’erreur localisée', async () => {
    const user = userEvent.setup();
    const anonymizePerson = vi
      .fn<PersonApi['anonymizePerson']>()
      .mockRejectedValue(new PersonApiError(403, 'ACCESS_DENIED'));
    renderSection({ language: 'ar', api: makePersonApi({ anonymizePerson }) });

    expect(document.documentElement.lang).toBe('ar');
    expect(document.documentElement.dir).toBe('rtl');
    expect(
      screen.getByRole('heading', { level: 3, name: 'إخفاء الهوية وفقًا للائحة GDPR' }),
    ).toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: 'إخفاء هوية الشخص (GDPR)' }));
    expect(screen.getByRole('dialog', { name: 'تأكيد إخفاء الهوية' })).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'تأكيد' })).toHaveFocus();
    await user.click(screen.getByRole('button', { name: 'تأكيد' }));

    expect(await screen.findByRole('alert')).toHaveTextContent(
      'تم رفض الوصول. هذا القسم مخصص للمسؤولين فقط.',
    );
  });
});
