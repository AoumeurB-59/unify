import { useState, type SubmitEvent } from 'react';
import { Alert, AlertDescription } from '@/components/ui/alert';
import { Badge } from '@/components/ui/badge';
import { Button } from '@/components/ui/button';
import { Card, CardContent } from '@/components/ui/card';
import type { ProfileApi, UserProfile } from '../api/profile';
import { formatDateTime } from '../formats/formatters';
import { useI18n } from '../i18n/I18nProvider';
import type { TranslationKey } from '../i18n/translations';
import { mapCancelEmailChangeError, mapEmailChangeError } from '../persons/errors';
import {
  clearFieldError,
  personFieldErrorKey,
  validateEmailChangeForm,
  type EmailChangeFormErrors,
} from '../persons/validation';
import { PersonFieldInput } from './PersonFieldInput';

const TITLE_ID = 'profile-email-title';
const NEW_EMAIL_ID = 'profile-new-email';

interface ProfileEmailSectionProps {
  profile: UserProfile;
  profileApi: ProfileApi;
  accessToken: string;
  onProfileUpdated: (profile: UserProfile) => void;
}

export function ProfileEmailSection({
  profile,
  profileApi,
  accessToken,
  onProfileUpdated,
}: ProfileEmailSectionProps) {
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
      const pending = await profileApi.requestEmailChange(accessToken, {
        email: trimmed,
        language,
      });
      setEditing(false);
      setEmail('');
      if (pending === null) {
        setSuccess('profile.email.success.unchanged');
      } else {
        onProfileUpdated({
          ...profile,
          pendingEmail: pending.pendingEmail,
          pendingEmailExpiresAt: pending.pendingEmailExpiresAt,
        });
        setSuccess('profile.email.success.requested');
      }
    } catch (caught) {
      const failure = mapEmailChangeError(caught);
      setFieldErrors(failure.fieldErrors);
      setGeneralError(failure.generalError);
    } finally {
      setSubmitting(false);
    }
  }

  async function handleResend() {
    if (profile.pendingEmail === null || submitting) {
      return;
    }
    setSubmitting(true);
    setGeneralError(null);
    setSuccess(null);
    try {
      const pending = await profileApi.requestEmailChange(accessToken, {
        email: profile.pendingEmail,
        language,
      });
      if (pending === null) {
        onProfileUpdated({ ...profile, pendingEmail: null, pendingEmailExpiresAt: null });
        setSuccess('profile.email.success.unchanged');
      } else {
        onProfileUpdated({
          ...profile,
          pendingEmail: pending.pendingEmail,
          pendingEmailExpiresAt: pending.pendingEmailExpiresAt,
        });
        setSuccess('profile.email.success.resent');
      }
    } catch (caught) {
      const failure = mapEmailChangeError(caught);
      setGeneralError(failure.generalError ?? 'profile.error.validation');
    } finally {
      setSubmitting(false);
    }
  }

  async function handleCancelRequest() {
    if (profile.pendingEmail === null || submitting) {
      return;
    }
    setSubmitting(true);
    setGeneralError(null);
    setSuccess(null);
    try {
      await profileApi.cancelEmailChange(accessToken);
      onProfileUpdated({ ...profile, pendingEmail: null, pendingEmailExpiresAt: null });
      setSuccess('profile.email.success.cancelled');
    } catch (caught) {
      setGeneralError(mapCancelEmailChangeError(caught));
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
          {t('profile.email.title')}
        </h3>
        {!editing && (
          <Button type="button" variant="secondary" disabled={submitting} onClick={startEditing}>
            {t('profile.email.editButton')}
          </Button>
        )}
      </div>

      {success !== null && (
        <Alert variant="success" role="status">
          <AlertDescription>{t(success)}</AlertDescription>
        </Alert>
      )}
      {generalError !== null && (
        <Alert variant="danger">
          <AlertDescription>{t(generalError)}</AlertDescription>
        </Alert>
      )}

      <Card>
        <CardContent className="space-y-3">
          <dl className="m-0 grid grid-cols-1 gap-x-6 gap-y-3 sm:grid-cols-[minmax(12rem,max-content)_1fr] [&_dd]:m-0 [&_dt]:text-sm [&_dt]:font-medium [&_dt]:text-muted-foreground">
            <dt>{t('profile.email.currentLabel')}</dt>
            <dd>
              <bdi>{profile.email}</bdi>
            </dd>
            {profile.pendingEmail !== null && (
              <>
                <dt>{t('profile.email.pendingEmailLabel')}</dt>
                <dd className="break-all">
                  <bdi>{profile.pendingEmail}</bdi>
                </dd>
                <dt>{t('profile.email.pendingExpiresLabel')}</dt>
                <dd>
                  <bdi>
                    {profile.pendingEmailExpiresAt === null
                      ? t('persons.notProvided')
                      : formatDateTime(profile.pendingEmailExpiresAt)}
                  </bdi>
                </dd>
              </>
            )}
          </dl>
          {profile.pendingEmail !== null && (
            <div className="space-y-3 border-t border-border pt-3">
              <div className="flex flex-wrap items-center gap-2">
                <Badge variant="warning">{t('profile.email.pendingStatus')}</Badge>
              </div>
              <p className="m-0 text-sm text-muted-foreground">{t('profile.email.pendingHint')}</p>
              <div className="flex flex-wrap gap-3">
                <Button
                  type="button"
                  variant="secondary"
                  disabled={submitting}
                  onClick={() => {
                    void handleResend();
                  }}
                >
                  {t('profile.email.resendButton')}
                </Button>
                <Button
                  type="button"
                  variant="outline"
                  disabled={submitting}
                  onClick={() => {
                    void handleCancelRequest();
                  }}
                >
                  {t('profile.email.cancelRequestButton')}
                </Button>
              </div>
            </div>
          )}
        </CardContent>
      </Card>

      {editing && (
        <form
          className="flex flex-col gap-4 rounded-xl border border-border bg-card p-5 text-card-foreground shadow-sm sm:p-6"
          aria-label={t('profile.email.editFormLabel')}
          noValidate
          onSubmit={(event) => {
            void handleSubmit(event);
          }}
        >
          <PersonFieldInput
            id={NEW_EMAIL_ID}
            label={t('profile.email.newEmailLabel')}
            type="email"
            value={email}
            required
            autoComplete="email"
            errorMessage={emailErrorMessage}
            onChange={(value) => {
              setEmail(value);
              setFieldErrors((current) => clearFieldError(current, 'email'));
            }}
          />
          <div className="flex flex-wrap gap-3 border-t border-border pt-4">
            <Button type="submit" disabled={submitting}>
              {t(submitting ? 'profile.email.saving' : 'profile.email.saveButton')}
            </Button>
            <Button type="button" variant="secondary" disabled={submitting} onClick={cancelEditing}>
              {t('profile.email.cancelButton')}
            </Button>
          </div>
        </form>
      )}
    </section>
  );
}
