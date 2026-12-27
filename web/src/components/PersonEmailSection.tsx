import { useState, type SubmitEvent } from 'react';
import { Alert, AlertDescription } from '@/components/ui/alert';
import { Badge } from '@/components/ui/badge';
import { Button } from '@/components/ui/button';
import { Card, CardContent } from '@/components/ui/card';
import type { Person, PersonApi } from '../api/persons';
import { formatDateTime } from '../formats/formatters';
import { useI18n } from '../i18n/I18nProvider';
import type { TranslationKey } from '../i18n/translations';
import { mapCancelPersonEmailChangeError, mapPersonEmailChangeError } from '../persons/errors';
import {
  clearFieldError,
  personFieldErrorKey,
  validateEmailChangeForm,
  type EmailChangeFormErrors,
} from '../persons/validation';
import { PersonFieldInput } from './PersonFieldInput';

const TITLE_ID = 'person-email-title';
const NEW_EMAIL_ID = 'person-new-email';

interface PersonEmailSectionProps {
  person: Person;
  personApi: PersonApi;
  accessToken: string;
  onPersonUpdated: (person: Person) => void;
  canManage?: boolean;
}

function EmailFeedback({
  success,
  generalError,
}: {
  success: TranslationKey | null;
  generalError: TranslationKey | null;
}) {
  const { t } = useI18n();
  if (success !== null) {
    return (
      <Alert variant="success" role="status">
        <AlertDescription>{t(success)}</AlertDescription>
      </Alert>
    );
  }
  if (generalError !== null) {
    return (
      <Alert variant="danger">
        <AlertDescription>{t(generalError)}</AlertDescription>
      </Alert>
    );
  }
  return null;
}

function PendingEmailFields({
  pendingEmail,
  pendingEmailExpiresAt,
}: {
  pendingEmail: string | null;
  pendingEmailExpiresAt: string | null;
}) {
  const { t } = useI18n();
  if (pendingEmail === null) {
    return null;
  }
  return (
    <>
      <dt>{t('persons.email.pendingEmailLabel')}</dt>
      <dd className="break-all">
        <bdi>{pendingEmail}</bdi>
      </dd>
      <dt>{t('persons.email.pendingExpiresLabel')}</dt>
      <dd>
        <bdi>
          {pendingEmailExpiresAt === null
            ? t('persons.notProvided')
            : formatDateTime(pendingEmailExpiresAt)}
        </bdi>
      </dd>
    </>
  );
}

interface PendingEmailActionsProps {
  pendingEmail: string | null;
  canManage: boolean;
  submitting: boolean;
  onResend: () => void;
  onCancel: () => void;
}

function PendingEmailActions({
  pendingEmail,
  canManage,
  submitting,
  onResend,
  onCancel,
}: PendingEmailActionsProps) {
  const { t } = useI18n();
  if (pendingEmail === null) {
    return null;
  }
  return (
    <div className="space-y-3 border-t border-border pt-3">
      <div className="flex flex-wrap items-center gap-2">
        <Badge variant="warning">{t('persons.email.pendingStatus')}</Badge>
      </div>
      <p className="m-0 text-sm text-muted-foreground">{t('persons.email.pendingHint')}</p>
      {canManage && (
        <div className="flex flex-wrap gap-3">
          <Button type="button" variant="secondary" disabled={submitting} onClick={onResend}>
            {t('persons.email.resendButton')}
          </Button>
          <Button type="button" variant="outline" disabled={submitting} onClick={onCancel}>
            {t('persons.email.cancelRequestButton')}
          </Button>
        </div>
      )}
    </div>
  );
}

interface EmailEditFormProps {
  email: string;
  errorMessage: string | undefined;
  submitting: boolean;
  onChange: (value: string) => void;
  onSubmit: (event: SubmitEvent<HTMLFormElement>) => void;
  onCancel: () => void;
}

function EmailEditForm({
  email,
  errorMessage,
  submitting,
  onChange,
  onSubmit,
  onCancel,
}: EmailEditFormProps) {
  const { t } = useI18n();
  return (
    <form
      className="flex flex-col gap-4 rounded-xl border border-border bg-card p-5 text-card-foreground shadow-sm sm:p-6"
      aria-label={t('persons.email.editFormLabel')}
      noValidate
      onSubmit={onSubmit}
    >
      <PersonFieldInput
        id={NEW_EMAIL_ID}
        label={t('persons.email.newEmailLabel')}
        type="email"
        value={email}
        required
        autoComplete="email"
        errorMessage={errorMessage}
        onChange={onChange}
      />
      <div className="flex flex-wrap gap-3 border-t border-border pt-4">
        <Button type="submit" disabled={submitting}>
          {t(submitting ? 'persons.email.saving' : 'persons.email.saveButton')}
        </Button>
        <Button type="button" variant="secondary" disabled={submitting} onClick={onCancel}>
          {t('persons.email.cancelButton')}
        </Button>
      </div>
    </form>
  );
}

export function PersonEmailSection({
  person,
  personApi,
  accessToken,
  onPersonUpdated,
  canManage = true,
}: PersonEmailSectionProps) {
  const { t, language } = useI18n();
  const [editing, setEditing] = useState(false);
  const [email, setEmail] = useState('');
  const [fieldErrors, setFieldErrors] = useState<EmailChangeFormErrors>({});
  const [generalError, setGeneralError] = useState<TranslationKey | null>(null);
  const [success, setSuccess] = useState<TranslationKey | null>(null);
  const [submitting, setSubmitting] = useState(false);

  function startEditing() {
    setEmail('');
    setFieldErrors({});
    setGeneralError(null);
    setSuccess(null);
    setEditing(true);
  }

  function cancelEditing() {
    if (!submitting) {
      setEditing(false);
      setFieldErrors({});
    }
  }

  function applyResult(
    result: Awaited<ReturnType<PersonApi['requestPersonEmailChange']>>,
    resent: boolean,
  ) {
    if (result.type === 'updated') {
      onPersonUpdated(result.person);
      setSuccess(
        result.person.email === person.email
          ? 'persons.email.success.unchangedDirect'
          : 'persons.email.success.updated',
      );
    } else if (result.type === 'pending') {
      onPersonUpdated({
        ...person,
        pendingEmail: result.pending.pendingEmail,
        pendingEmailExpiresAt: result.pending.pendingEmailExpiresAt,
      });
      setSuccess(resent ? 'persons.email.success.resent' : 'persons.email.success.requested');
    } else {
      if (resent) {
        onPersonUpdated({ ...person, pendingEmail: null, pendingEmailExpiresAt: null });
      }
      setSuccess('persons.email.success.unchanged');
    }
  }

  async function handleSubmit(event: SubmitEvent<HTMLFormElement>) {
    event.preventDefault();
    if (submitting) {
      return;
    }
    const trimmed = email.trim();
    const validationErrors = validateEmailChangeForm({ email: trimmed });
    setFieldErrors(validationErrors);
    setGeneralError(null);
    setSuccess(null);
    if (Object.keys(validationErrors).length > 0) {
      return;
    }
    setSubmitting(true);
    try {
      const result = await personApi.requestPersonEmailChange(accessToken, person.id, {
        email: trimmed,
        language,
      });
      setEditing(false);
      setEmail('');
      applyResult(result, false);
    } catch (caught) {
      const failure = mapPersonEmailChangeError(caught);
      setFieldErrors(failure.fieldErrors);
      setGeneralError(failure.generalError);
    } finally {
      setSubmitting(false);
    }
  }

  async function handleResend() {
    if (person.pendingEmail === null || submitting) {
      return;
    }
    setSubmitting(true);
    setGeneralError(null);
    setSuccess(null);
    try {
      const result = await personApi.requestPersonEmailChange(accessToken, person.id, {
        email: person.pendingEmail,
        language,
      });
      applyResult(result, true);
    } catch (caught) {
      const failure = mapPersonEmailChangeError(caught);
      setGeneralError(failure.generalError ?? 'persons.email.error.request');
    } finally {
      setSubmitting(false);
    }
  }

  async function handleCancelRequest() {
    if (person.pendingEmail === null || submitting) {
      return;
    }
    setSubmitting(true);
    setGeneralError(null);
    setSuccess(null);
    try {
      await personApi.cancelPersonEmailChange(accessToken, person.id);
      onPersonUpdated({ ...person, pendingEmail: null, pendingEmailExpiresAt: null });
      setSuccess('persons.email.success.cancelled');
    } catch (caught) {
      setGeneralError(mapCancelPersonEmailChangeError(caught));
    } finally {
      setSubmitting(false);
    }
  }

  const emailErrorMessage =
    fieldErrors.email === undefined ? undefined : t(personFieldErrorKey(fieldErrors.email));

  return (
    <section className="space-y-3" aria-labelledby={TITLE_ID}>
      <div className="flex flex-wrap items-center justify-between gap-3">
        <h3 id={TITLE_ID} className="m-0">
          {t('persons.email.title')}
        </h3>
        {canManage && !editing && (
          <Button type="button" variant="secondary" disabled={submitting} onClick={startEditing}>
            {t('persons.email.editButton')}
          </Button>
        )}
      </div>

      <EmailFeedback success={success} generalError={generalError} />

      <Card>
        <CardContent className="space-y-3">
          <dl className="m-0 grid grid-cols-1 gap-x-6 gap-y-3 sm:grid-cols-[minmax(12rem,max-content)_1fr] [&_dd]:m-0 [&_dt]:text-sm [&_dt]:font-medium [&_dt]:text-muted-foreground">
            <dt>{t('persons.email.currentLabel')}</dt>
            <dd className="break-all">
              <bdi>{person.email}</bdi>
            </dd>
            <PendingEmailFields
              pendingEmail={person.pendingEmail}
              pendingEmailExpiresAt={person.pendingEmailExpiresAt}
            />
          </dl>
          <PendingEmailActions
            pendingEmail={person.pendingEmail}
            canManage={canManage}
            submitting={submitting}
            onResend={() => {
              void handleResend();
            }}
            onCancel={() => {
              void handleCancelRequest();
            }}
          />
        </CardContent>
      </Card>

      {canManage && editing && (
        <EmailEditForm
          email={email}
          errorMessage={emailErrorMessage}
          submitting={submitting}
          onChange={(value) => {
            setEmail(value);
            setFieldErrors((current) => clearFieldError(current, 'email'));
          }}
          onSubmit={(event) => {
            void handleSubmit(event);
          }}
          onCancel={cancelEditing}
        />
      )}
    </section>
  );
}
