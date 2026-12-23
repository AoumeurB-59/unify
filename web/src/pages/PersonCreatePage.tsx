import { Input } from '@/components/ui/input';
import { Label } from '@/components/ui/label';
import { buttonVariants } from '@/components/ui/button';
import { useState, type SubmitEvent } from 'react';
import type { CreatePersonInput, Person, PersonApi } from '../api/persons';
import { useI18n } from '../i18n/I18nProvider';
import type { TranslationKey } from '../i18n/translations';
import { mapCreatePersonError } from '../persons/errors';
import {
  personFieldErrorKey,
  validatePersonForm,
  type PersonField,
  type PersonFormErrors,
  type PersonFormValues,
} from '../persons/validation';

const EMPTY_VALUES: PersonFormValues = {
  lastName: '',
  firstName: '',
  birthDate: '',
  email: '',
  phone: '',
};

interface PersonCreatePageProps {
  personApi: PersonApi;
  accessToken: string;
  onCreated: (person: Person) => void;
  onCancel: () => void;
}

interface PersonFieldInputProps {
  id: PersonField;
  label: string;
  type: 'text' | 'email' | 'date' | 'tel';
  value: string;
  required?: boolean;
  autoComplete: string;
  errorMessage?: string;
  onChange: (field: PersonField, value: string) => void;
}

function PersonFieldInput({
  id,
  label,
  type,
  value,
  required = false,
  autoComplete,
  errorMessage,
  onChange,
}: PersonFieldInputProps) {
  const errorId = `${id}-error`;
  return (
    <div className="flex flex-col gap-1.5">
      <Label htmlFor={id}>{label}</Label>
      <Input
        id={id}
        name={id}
        type={type}
        value={value}
        required={required}
        autoComplete={autoComplete}
        aria-invalid={errorMessage === undefined ? undefined : true}
        aria-describedby={errorMessage === undefined ? undefined : errorId}
        onChange={(event) => {
          onChange(id, event.target.value);
        }}
      />
      {errorMessage !== undefined && (
        <p id={errorId} className="text-sm text-destructive">
          {errorMessage}
        </p>
      )}
    </div>
  );
}

function toCreateInput(values: PersonFormValues): CreatePersonInput {
  const phone = values.phone.trim();
  return {
    lastName: values.lastName.trim(),
    firstName: values.firstName.trim(),
    birthDate: values.birthDate.trim(),
    email: values.email.trim(),
    ...(phone.length > 0 ? { phone } : {}),
  };
}

function clearFieldError(errors: PersonFormErrors, field: PersonField): PersonFormErrors {
  const next: PersonFormErrors = {};
  for (const key of Object.keys(errors) as PersonField[]) {
    const code = errors[key];
    if (key !== field && code !== undefined) {
      next[key] = code;
    }
  }
  return next;
}

export function PersonCreatePage({
  personApi,
  accessToken,
  onCreated,
  onCancel,
}: PersonCreatePageProps) {
  const { t } = useI18n();
  const [values, setValues] = useState<PersonFormValues>(EMPTY_VALUES);
  const [errors, setErrors] = useState<PersonFormErrors>({});
  const [generalError, setGeneralError] = useState<TranslationKey | null>(null);
  const [submitting, setSubmitting] = useState(false);

  function handleFieldChange(field: PersonField, value: string) {
    setValues((current) => ({ ...current, [field]: value }));
    setErrors((current) =>
      current[field] === undefined ? current : clearFieldError(current, field),
    );
  }

  function fieldErrorMessage(field: PersonField): string | undefined {
    const code = errors[field];
    return code === undefined ? undefined : t(personFieldErrorKey(code));
  }

  async function handleSubmit(event: SubmitEvent<HTMLFormElement>) {
    event.preventDefault();
    if (submitting) {
      return;
    }
    const validationErrors = validatePersonForm(values);
    setGeneralError(null);
    setErrors(validationErrors);
    if (Object.keys(validationErrors).length > 0) {
      return;
    }
    setSubmitting(true);
    try {
      const created = await personApi.createPerson(accessToken, toCreateInput(values));
      onCreated(created);
    } catch (error) {
      const failure = mapCreatePersonError(error);
      setErrors(failure.fieldErrors);
      setGeneralError(failure.generalError);
      setSubmitting(false);
    }
  }

  const hasFieldErrors = Object.keys(errors).length > 0;

  return (
    <div className="space-y-5">
      <h2 id="person-create-title">{t('persons.createTitle')}</h2>
      <form
        className="flex flex-col gap-4 rounded-xl border border-border bg-card p-5"
        aria-labelledby="person-create-title"
        noValidate
        onSubmit={(event) => {
          void handleSubmit(event);
        }}
      >
        {hasFieldErrors && (
          <p
            role="alert"
            className="rounded-md border-s-4 border-destructive bg-[var(--color-danger-surface)] px-4 py-3 text-sm text-destructive"
          >
            {t('persons.error.form')}
          </p>
        )}
        {generalError !== null && (
          <p
            role="alert"
            className="rounded-md border-s-4 border-destructive bg-[var(--color-danger-surface)] px-4 py-3 text-sm text-destructive"
          >
            {t(generalError)}
          </p>
        )}

        <div className="grid grid-cols-[repeat(auto-fit,minmax(15rem,1fr))] gap-4">
          <PersonFieldInput
            id="lastName"
            label={t('persons.lastName')}
            type="text"
            value={values.lastName}
            required
            autoComplete="family-name"
            errorMessage={fieldErrorMessage('lastName')}
            onChange={handleFieldChange}
          />
          <PersonFieldInput
            id="firstName"
            label={t('persons.firstName')}
            type="text"
            value={values.firstName}
            required
            autoComplete="given-name"
            errorMessage={fieldErrorMessage('firstName')}
            onChange={handleFieldChange}
          />
          <PersonFieldInput
            id="birthDate"
            label={t('persons.birthDate')}
            type="date"
            value={values.birthDate}
            required
            autoComplete="bday"
            errorMessage={fieldErrorMessage('birthDate')}
            onChange={handleFieldChange}
          />
          <PersonFieldInput
            id="email"
            label={t('persons.email')}
            type="email"
            value={values.email}
            required
            autoComplete="email"
            errorMessage={fieldErrorMessage('email')}
            onChange={handleFieldChange}
          />
          <PersonFieldInput
            id="phone"
            label={t('persons.phoneOptional')}
            type="tel"
            value={values.phone}
            autoComplete="tel"
            errorMessage={fieldErrorMessage('phone')}
            onChange={handleFieldChange}
          />
        </div>

        <div className="flex flex-wrap gap-3">
          <button type="submit" className={buttonVariants()} disabled={submitting}>
            {t(submitting ? 'persons.submitting' : 'persons.submitCreate')}
          </button>
          <button
            type="button"
            className={buttonVariants({ variant: 'secondary' })}
            onClick={onCancel}
          >
            {t('persons.cancel')}
          </button>
        </div>
      </form>
    </div>
  );
}
