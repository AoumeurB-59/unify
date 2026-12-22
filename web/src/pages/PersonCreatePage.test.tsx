import userEvent from '@testing-library/user-event';
import { act, fireEvent, render, screen, waitFor } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { PersonApiError, type Person, type PersonApi } from '../api/persons';
import { LANGUAGE_STORAGE_KEY } from '../i18n/translations';
import { PreferencesProvider } from '../preferences/PreferencesProvider';
import { TEST_PERSON, makePerson, makePersonApi } from '../test/fixtures';
import { PersonCreatePage } from './PersonCreatePage';

const ACCESS_TOKEN = 'jeton-test';

interface RenderOptions {
  api?: PersonApi;
  language?: 'fr' | 'ar';
  onCreated?: (person: Person) => void;
  onCancel?: () => void;
}

function renderCreate({
  api = makePersonApi(),
  language = 'fr',
  onCreated = vi.fn<(person: Person) => void>(),
  onCancel = vi.fn<() => void>(),
}: RenderOptions = {}) {
  window.localStorage.setItem(LANGUAGE_STORAGE_KEY, language);
  render(
    <PreferencesProvider>
      <PersonCreatePage
        personApi={api}
        accessToken={ACCESS_TOKEN}
        onCreated={onCreated}
        onCancel={onCancel}
      />
    </PreferencesProvider>,
  );
  return { api, onCreated, onCancel };
}

function fillValidForm(withPhone = true) {
  fireEvent.change(screen.getByLabelText('Nom'), { target: { value: '  Dupont  ' } });
  fireEvent.change(screen.getByLabelText('Prénom'), { target: { value: ' Marie ' } });
  fireEvent.change(screen.getByLabelText('Date de naissance'), {
    target: { value: '1990-05-12' },
  });
  fireEvent.change(screen.getByLabelText('E-mail'), {
    target: { value: '  marie.dupont@example.test ' },
  });
  if (withPhone) {
    fireEvent.change(screen.getByLabelText('Téléphone (facultatif)'), {
      target: { value: ' +33 6 12 34 56 78 ' },
    });
  }
}

beforeEach(() => {
  window.localStorage.clear();
});

afterEach(() => {
  vi.restoreAllMocks();
});

describe('PersonCreatePage en français', () => {
  it('affiche les champs obligatoires et un bouton d’annulation', () => {
    const { onCancel } = renderCreate();

    expect(
      screen.getByRole('heading', { level: 2, name: 'Créer une Personne' }),
    ).toBeInTheDocument();
    expect(screen.getByRole('form', { name: 'Créer une Personne' })).toBeInTheDocument();
    expect(screen.getByLabelText('Nom')).toBeInTheDocument();
    expect(screen.getByLabelText('Prénom')).toBeInTheDocument();
    expect(screen.getByLabelText('Date de naissance')).toBeInTheDocument();
    expect(screen.getByLabelText('E-mail')).toBeInTheDocument();
    expect(screen.getByLabelText('Téléphone (facultatif)')).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Créer la Personne' })).toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: 'Annuler' }));
    expect(onCancel).toHaveBeenCalledOnce();
  });

  it('valide les champs obligatoires avec des messages localisés et accessibles', async () => {
    const user = userEvent.setup();
    const createPerson = vi.fn<PersonApi['createPerson']>();
    renderCreate({ api: makePersonApi({ createPerson }) });

    await user.click(screen.getByRole('button', { name: 'Créer la Personne' }));

    expect(screen.getByRole('alert')).toHaveTextContent('Le formulaire contient des erreurs.');
    expect(createPerson).not.toHaveBeenCalled();
    expect(screen.getAllByText('Ce champ est obligatoire.')).toHaveLength(4);

    for (const label of ['Nom', 'Prénom', 'Date de naissance', 'E-mail']) {
      const input = screen.getByLabelText(label);
      expect(input).toHaveAttribute('aria-invalid', 'true');
      const describedBy = input.getAttribute('aria-describedby');
      expect(describedBy).not.toBeNull();
      expect(document.getElementById(describedBy ?? '')).toHaveTextContent(
        'Ce champ est obligatoire.',
      );
    }
    const phone = screen.getByLabelText('Téléphone (facultatif)');
    expect(phone).not.toHaveAttribute('aria-invalid');
    expect(phone).not.toHaveAttribute('aria-describedby');
  });

  it('efface l’erreur d’un champ dès qu’il est modifié', async () => {
    const user = userEvent.setup();
    renderCreate();

    await user.click(screen.getByRole('button', { name: 'Créer la Personne' }));
    const lastName = screen.getByLabelText('Nom');
    expect(lastName).toHaveAttribute('aria-invalid', 'true');

    fireEvent.change(lastName, { target: { value: 'Dupont' } });

    expect(lastName).not.toHaveAttribute('aria-invalid');
    expect(lastName).not.toHaveAttribute('aria-describedby');
    expect(screen.getAllByText('Ce champ est obligatoire.')).toHaveLength(3);
  });

  it('signale un e-mail invalide et une date de naissance future', async () => {
    const user = userEvent.setup();
    const createPerson = vi.fn<PersonApi['createPerson']>();
    renderCreate({ api: makePersonApi({ createPerson }) });

    await user.type(screen.getByLabelText('Nom'), 'Dupont');
    await user.type(screen.getByLabelText('Prénom'), 'Marie');
    fireEvent.change(screen.getByLabelText('Date de naissance'), {
      target: { value: '2999-01-01' },
    });
    await user.type(screen.getByLabelText('E-mail'), 'pas-un-email');
    await user.click(screen.getByRole('button', { name: 'Créer la Personne' }));

    expect(screen.getByRole('alert')).toHaveTextContent('Le formulaire contient des erreurs.');
    expect(screen.getByText('Adresse e-mail invalide.')).toBeInTheDocument();
    expect(screen.getByText('Date de naissance invalide.')).toBeInTheDocument();
    expect(createPerson).not.toHaveBeenCalled();
  });

  it('crée une Personne avec les valeurs normalisées puis navigue vers sa fiche', async () => {
    const user = userEvent.setup();
    const created = makePerson({ id: '00000000-0000-0000-0000-000000000099' });
    const createPerson = vi.fn<PersonApi['createPerson']>().mockResolvedValue(created);
    const onCreated = vi.fn<(person: Person) => void>();
    renderCreate({ api: makePersonApi({ createPerson }), onCreated });

    fillValidForm();
    await user.click(screen.getByRole('button', { name: 'Créer la Personne' }));

    await waitFor(() => {
      expect(onCreated).toHaveBeenCalledWith(created);
    });
    expect(createPerson).toHaveBeenCalledWith(ACCESS_TOKEN, {
      lastName: 'Dupont',
      firstName: 'Marie',
      birthDate: '1990-05-12',
      email: 'marie.dupont@example.test',
      phone: '+33 6 12 34 56 78',
    });
  });

  it('désactive la soumission pendant l’appel et omet un téléphone vide', async () => {
    const user = userEvent.setup();
    let resolve: (person: Person) => void = () => undefined;
    const pending = new Promise<Person>((done) => {
      resolve = done;
    });
    const createPerson = vi.fn<PersonApi['createPerson']>().mockReturnValue(pending);
    const onCreated = vi.fn<(person: Person) => void>();
    renderCreate({ api: makePersonApi({ createPerson }), onCreated });

    fillValidForm(false);
    await user.click(screen.getByRole('button', { name: 'Créer la Personne' }));

    expect(await screen.findByRole('button', { name: 'Création…' })).toBeDisabled();
    expect(createPerson).toHaveBeenCalledWith(ACCESS_TOKEN, {
      lastName: 'Dupont',
      firstName: 'Marie',
      birthDate: '1990-05-12',
      email: 'marie.dupont@example.test',
    });
    fireEvent.submit(screen.getByRole('form', { name: 'Créer une Personne' }));
    expect(createPerson).toHaveBeenCalledOnce();

    await act(async () => {
      resolve(TEST_PERSON);
      await pending;
    });
    expect(onCreated).toHaveBeenCalledWith(TEST_PERSON);
  });

  it('affiche un message localisé si l’e-mail existe déjà', async () => {
    const user = userEvent.setup();
    const createPerson = vi
      .fn<PersonApi['createPerson']>()
      .mockRejectedValue(new PersonApiError(409, 'PERSON_EMAIL_ALREADY_EXISTS'));
    renderCreate({ api: makePersonApi({ createPerson }) });

    fillValidForm();
    await user.click(screen.getByRole('button', { name: 'Créer la Personne' }));

    expect(
      await screen.findByText('Une Personne avec cet e-mail existe déjà.'),
    ).toBeInTheDocument();
    expect(screen.getByRole('alert')).toHaveTextContent('Le formulaire contient des erreurs.');
    const email = screen.getByLabelText('E-mail');
    expect(email).toHaveAttribute('aria-invalid', 'true');
    expect(document.getElementById(email.getAttribute('aria-describedby') ?? '')).toHaveTextContent(
      'Une Personne avec cet e-mail existe déjà.',
    );
    expect(screen.getByRole('button', { name: 'Créer la Personne' })).toBeEnabled();
  });

  it('affiche les erreurs de validation renvoyées par le serveur par champ', async () => {
    const user = userEvent.setup();
    const createPerson = vi.fn<PersonApi['createPerson']>().mockRejectedValue(
      new PersonApiError(400, 'VALIDATION_ERROR', [
        { field: 'lastName', code: 'TOO_LONG' },
        { field: 'phone', code: 'CODE_INCONNU' },
        { field: 'champInconnu', code: 'REQUIRED' },
      ]),
    );
    renderCreate({ api: makePersonApi({ createPerson }) });

    fillValidForm();
    await user.click(screen.getByRole('button', { name: 'Créer la Personne' }));

    expect(
      await screen.findByText('Ce champ dépasse la longueur maximale autorisée.'),
    ).toBeInTheDocument();
    expect(screen.getByText('Valeur invalide.')).toBeInTheDocument();
    expect(screen.getByRole('alert')).toHaveTextContent('Le formulaire contient des erreurs.');
  });

  it('signale une validation serveur sans détail ou une erreur passagère', async () => {
    const user = userEvent.setup();
    const createPerson = vi
      .fn<PersonApi['createPerson']>()
      .mockRejectedValueOnce(new PersonApiError(400, 'VALIDATION_ERROR'))
      .mockRejectedValueOnce(new Error('réseau'))
      .mockRejectedValueOnce(new PersonApiError(400, 'INVALID_REQUEST'));
    renderCreate({ api: makePersonApi({ createPerson }) });

    fillValidForm();
    await user.click(screen.getByRole('button', { name: 'Créer la Personne' }));
    expect(await screen.findByRole('alert')).toHaveTextContent('Certains champs sont invalides.');

    await user.click(screen.getByRole('button', { name: 'Créer la Personne' }));
    expect(await screen.findByRole('alert')).toHaveTextContent('Impossible de créer la Personne.');
    expect(screen.getByRole('button', { name: 'Créer la Personne' })).toBeEnabled();

    await user.click(screen.getByRole('button', { name: 'Créer la Personne' }));
    expect(await screen.findByRole('alert')).toHaveTextContent('La requête est invalide.');
  });

  it('affiche un accès refusé ou une session expirée', async () => {
    const user = userEvent.setup();
    const createPerson = vi
      .fn<PersonApi['createPerson']>()
      .mockRejectedValueOnce(new PersonApiError(403, 'ACCESS_DENIED'))
      .mockRejectedValueOnce(new PersonApiError(401, null));
    renderCreate({ api: makePersonApi({ createPerson }) });

    fillValidForm();
    await user.click(screen.getByRole('button', { name: 'Créer la Personne' }));
    expect(await screen.findByRole('alert')).toHaveTextContent(
      'Accès refusé. Cette section est réservée aux administrateurs.',
    );

    await user.click(screen.getByRole('button', { name: 'Créer la Personne' }));
    await waitFor(() => {
      expect(screen.getByRole('alert')).toHaveTextContent(
        'Votre session a expiré. Veuillez vous reconnecter.',
      );
    });
  });

  it('permet de naviguer au clavier dans le formulaire', async () => {
    const user = userEvent.setup();
    renderCreate();

    await user.tab();
    expect(screen.getByLabelText('Nom')).toHaveFocus();
    await user.tab();
    expect(screen.getByLabelText('Prénom')).toHaveFocus();
    await user.tab();
    expect(screen.getByLabelText('Date de naissance')).toHaveFocus();
    await user.tab();
    expect(screen.getByLabelText('E-mail')).toHaveFocus();
    await user.tab();
    expect(screen.getByLabelText('Téléphone (facultatif)')).toHaveFocus();
  });
});

describe('PersonCreatePage en arabe', () => {
  it('affiche le formulaire et les messages d’erreur en arabe, en RTL', async () => {
    const user = userEvent.setup();
    const createPerson = vi.fn<PersonApi['createPerson']>();
    renderCreate({ api: makePersonApi({ createPerson }), language: 'ar' });

    expect(document.documentElement.lang).toBe('ar');
    expect(document.documentElement.dir).toBe('rtl');
    expect(document.documentElement.style.getPropertyValue('--font-family-base')).toContain(
      'Noto Sans Arabic',
    );

    expect(screen.getByRole('heading', { level: 2, name: 'إنشاء شخص' })).toBeInTheDocument();
    expect(screen.getByLabelText('اللقب')).toBeInTheDocument();
    expect(screen.getByLabelText('الاسم الشخصي')).toBeInTheDocument();
    expect(screen.getByLabelText('تاريخ الميلاد')).toBeInTheDocument();
    expect(screen.getByLabelText('البريد الإلكتروني')).toBeInTheDocument();
    expect(screen.getByLabelText('الهاتف (اختياري)')).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'إنشاء الشخص' })).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'إلغاء' })).toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: 'إنشاء الشخص' }));

    expect(screen.getByRole('alert')).toHaveTextContent('يحتوي النموذج على أخطاء.');
    expect(screen.getAllByText('هذا الحقل مطلوب.')).toHaveLength(4);
    expect(createPerson).not.toHaveBeenCalled();
  });
});
