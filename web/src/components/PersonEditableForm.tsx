import { useState, type SubmitEvent } from 'react';
import { Alert, AlertDescription } from '@/components/ui/alert';
import { Button } from '@/components/ui/button';
import { useI18n } from '../i18n/I18nProvider';
import type { TranslationKey } from '../i18n/translations';
import {
  clearFieldError,
  personFieldErrorKey,
  validateProfileForm,
  type ProfileEditableField,
  type ProfileFormErrors,
  type ProfileFormValues,
} from '../persons/validation';
import { PersonFieldInput } from './PersonFieldInput';

export interface EditablePersonUpdate {
  lastName: string;
  firstName: string;
  birthDate: string;
  phone: string | null;
}

interface PersonEditableFormProps {
  initialValues: ProfileFormValues;
  formLabel: string;
  saveLabel: string;
  savingLabel: string;
  mapError: (error: unknown) => {
    fieldErrors: ProfileFormErrors;
    generalError: TranslationKey | null;
  };
  onSubmit: (update: EditablePersonUpdate) => Promise<void>;
  onCancel: () => void;
}

export function PersonEditableForm({
  initialValues,
  formLabel,
  saveLabel,
  savingLabel,
  mapError,
  onSubmit,
  onCancel,
}: PersonEditableFormProps) {
  const { t } = useI18n();
  const [values, setValues] = useState<ProfileFormValues>(initialValues);
  const [errors, setErrors] = useState<ProfileFormErrors>({});
  const [generalError, setGeneralError] = useState<TranslationKey | null>(null);
  const [submitting, setSubmitting] = useState(false);

  function handleFieldChange(field: ProfileEditableField, value: string) {
    setValues((current) => ({ ...current, [field]: value }));
    setErrors((current) =>
      current[field] === undefined ? current : clearFieldError(current, field),
    );
  }

  function fieldErrorMessage(field: ProfileEditableField): string | undefined {
    const code = errors[field];
    return code === undefined ? undefined : t(personFieldErrorKey(code));
  }

  async function handleSubmit(event: SubmitEvent<HTMLFormElement>) {
    event.preventDefault();
    if (submitting) {
      return;
    }
    const validationErrors = validateProfileForm(values);
    setGeneralError(null);
    setErrors(validationErrors);
    if (Object.keys(validationErrors).length > 0) {
      return;
    }
    setSubmitting(true);
    try {
      const phone = values.phone.trim();
      await onSubmit({
        lastName: values.lastName.trim(),
        firstName: values.firstName.trim(),
        birthDate: values.birthDate.trim(),
        phone: phone.length > 0 ? phone : null,
      });
    } catch (caught) {
      const failure = mapError(caught);
      setErrors(failure.fieldErrors);
      setGeneralError(failure.generalError);
    } finally {
      setSubmitting(false);
    }
  }

  const hasFieldErrors = Object.keys(errors).length > 0;

  return (
    <form
      className="flex flex-col gap-5 rounded-xl border border-border bg-card p-5 text-card-foreground shadow-sm sm:p-6"
      aria-label={formLabel}
      noValidate
      onSubmit={(event) => {
        void handleSubmit(event);
      }}
    >
      {generalError !== null && (
        <Alert variant="danger">
          <AlertDescription>{t(generalError)}</AlertDescription>
        </Alert>
      )}
      {hasFieldErrors && (
        <Alert variant="danger">
          <AlertDescription>{t('persons.error.form')}</AlertDescription>
        </Alert>
      )}
      <div className="grid gap-4 sm:grid-cols-2">
        <PersonFieldInput
          id="lastName"
          label={t('persons.lastName')}
          type="text"
          value={values.lastName}
          required
          autoComplete="family-name"
          errorMessage={fieldErrorMessage('lastName')}
          onChange={(value) => {
            handleFieldChange('lastName', value);
          }}
        />
        <PersonFieldInput
          id="firstName"
          label={t('persons.firstName')}
          type="text"
          value={values.firstName}
          required
          autoComplete="given-name"
          errorMessage={fieldErrorMessage('firstName')}
          onChange={(value) => {
            handleFieldChange('firstName', value);
          }}
        />
        <PersonFieldInput
          id="birthDate"
          label={t('persons.birthDate')}
          type="date"
          value={values.birthDate}
          required
          autoComplete="bday"
          errorMessage={fieldErrorMessage('birthDate')}
          onChange={(value) => {
            handleFieldChange('birthDate', value);
          }}
        />
        <PersonFieldInput
          id="phone"
          label={t('persons.phoneOptional')}
          type="tel"
          value={values.phone}
          autoComplete="tel"
          errorMessage={fieldErrorMessage('phone')}
          onChange={(value) => {
            handleFieldChange('phone', value);
          }}
        />
      </div>
      <div className="flex flex-wrap gap-3 border-t border-border pt-4">
        <Button type="submit" disabled={submitting}>
          {submitting ? savingLabel : saveLabel}
        </Button>
        <Button
          type="button"
          variant="secondary"
          disabled={submitting}
          onClick={() => {
            if (!submitting) {
              onCancel();
            }
          }}
        >
          {t('persons.cancel')}
        </Button>
      </div>
    </form>
  );
}
