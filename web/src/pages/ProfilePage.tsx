import { Alert, AlertDescription } from '@/components/ui/alert';
import { Button } from '@/components/ui/button';
import { Card, CardContent } from '@/components/ui/card';
import { PageHeader } from '@/components/patterns/page-header';
import { useState, type ReactNode, type SubmitEvent } from 'react';
import type { LoginHistoryApi } from '../api/loginHistory';
import type { ProfileApi, UserProfile } from '../api/profile';
import { LoginHistorySection } from '../components/LoginHistorySection';
import { PersonFieldInput } from '../components/PersonFieldInput';
import { ProfileBadges } from '../components/ProfileBadges';
import {
  REGIONAL_TIME_ZONE_LABEL,
  formatCurrency,
  formatDate,
  formatIsoDate,
  formatTime,
} from '../formats/formatters';
import { useI18n } from '../i18n/I18nProvider';
import type { TranslationKey } from '../i18n/translations';
import { mapUpdateProfileError } from '../persons/errors';
import {
  clearFieldError,
  personFieldErrorKey,
  validateProfileForm,
  type ProfileEditableField,
  type ProfileFormErrors,
  type ProfileFormValues,
} from '../persons/validation';

const REGIONAL_CURRENCY_SAMPLE = 1234.56;

function DetailList({ children }: { children: ReactNode }) {
  return (
    <Card>
      <CardContent>
        <dl className="m-0 grid grid-cols-1 gap-x-6 gap-y-3 sm:grid-cols-[minmax(9rem,max-content)_1fr] [&_dd]:m-0 [&_dt]:text-sm [&_dt]:font-medium [&_dt]:text-muted-foreground">
          {children}
        </dl>
      </CardContent>
    </Card>
  );
}

interface ProfilePageProps {
  profile: UserProfile;
  profileApi: ProfileApi;
  loginHistoryApi: LoginHistoryApi;
  accessToken: string;
  onProfileUpdated: (profile: UserProfile) => void;
}

function formValues(profile: UserProfile): ProfileFormValues {
  return {
    lastName: profile.lastName,
    firstName: profile.firstName,
    phone: profile.phone ?? '',
  };
}

export function ProfilePage({
  profile,
  profileApi,
  loginHistoryApi,
  accessToken,
  onProfileUpdated,
}: ProfilePageProps) {
  const { t } = useI18n();
  const now = new Date();
  const [localProfile, setLocalProfile] = useState<{ source: UserProfile; value: UserProfile }>({
    source: profile,
    value: profile,
  });
  const currentProfile = localProfile.source === profile ? localProfile.value : profile;
  const [editing, setEditing] = useState(false);
  const [values, setValues] = useState<ProfileFormValues>(() => formValues(profile));
  const [errors, setErrors] = useState<ProfileFormErrors>({});
  const [generalError, setGeneralError] = useState<TranslationKey | null>(null);
  const [success, setSuccess] = useState(false);
  const [submitting, setSubmitting] = useState(false);

  function startEditing() {
    setValues(formValues(currentProfile));
    setErrors({});
    setGeneralError(null);
    setSuccess(false);
    setEditing(true);
  }

  function cancelEditing() {
    if (submitting) {
      return;
    }
    setEditing(false);
    setErrors({});
    setGeneralError(null);
  }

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
    setSuccess(false);
    if (Object.keys(validationErrors).length > 0) {
      return;
    }
    setSubmitting(true);
    try {
      const phone = values.phone.trim();
      const updated = await profileApi.updateMyPerson(accessToken, {
        lastName: values.lastName.trim(),
        firstName: values.firstName.trim(),
        phone: phone.length > 0 ? phone : null,
      });
      setLocalProfile({ source: profile, value: updated });
      setEditing(false);
      setSuccess(true);
      onProfileUpdated(updated);
    } catch (caught) {
      const failure = mapUpdateProfileError(caught);
      setErrors(failure.fieldErrors);
      setGeneralError(failure.generalError);
    } finally {
      setSubmitting(false);
    }
  }

  const hasFieldErrors = Object.keys(errors).length > 0;

  return (
    <div className="space-y-6">
      <PageHeader title={t('profile.title')} />

      <section className="space-y-3" aria-labelledby="profile-identity-title">
        <div className="flex flex-wrap items-center justify-between gap-3">
          <h3 id="profile-identity-title" className="m-0">
            {t('profile.identityTitle')}
          </h3>
          {!editing && (
            <Button type="button" variant="secondary" onClick={startEditing}>
              {t('profile.editButton')}
            </Button>
          )}
        </div>

        {success && (
          <Alert variant="success" role="status">
            <AlertDescription>{t('profile.success.updated')}</AlertDescription>
          </Alert>
        )}
        {generalError !== null && (
          <Alert variant="danger">
            <AlertDescription>{t(generalError)}</AlertDescription>
          </Alert>
        )}

        {editing ? (
          <>
            <DetailList>
              <dt>{t('profile.birthDate')}</dt>
              <dd>
                <bdi>{formatIsoDate(currentProfile.birthDate)}</bdi>
              </dd>
              <dt>{t('profile.email')}</dt>
              <dd>
                <bdi>{currentProfile.email}</bdi>
              </dd>
            </DetailList>
            <p className="m-0 text-sm text-muted-foreground">{t('profile.readOnlyHint')}</p>
            <form
              className="flex flex-col gap-5 rounded-xl border border-border bg-card p-5 text-card-foreground shadow-sm sm:p-6"
              aria-label={t('profile.editFormLabel')}
              noValidate
              onSubmit={(event) => {
                void handleSubmit(event);
              }}
            >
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
                  {t(submitting ? 'profile.saving' : 'profile.save')}
                </Button>
                <Button
                  type="button"
                  variant="secondary"
                  disabled={submitting}
                  onClick={cancelEditing}
                >
                  {t('persons.cancel')}
                </Button>
              </div>
            </form>
          </>
        ) : (
          <DetailList>
            <dt>{t('profile.lastName')}</dt>
            <dd>{currentProfile.lastName}</dd>
            <dt>{t('profile.firstName')}</dt>
            <dd>{currentProfile.firstName}</dd>
            <dt>{t('profile.birthDate')}</dt>
            <dd>
              <bdi>{formatIsoDate(currentProfile.birthDate)}</bdi>
            </dd>
            <dt>{t('profile.email')}</dt>
            <dd>
              <bdi>{currentProfile.email}</bdi>
            </dd>
            <dt>{t('profile.phone')}</dt>
            <dd>
              <bdi>{currentProfile.phone ?? t('persons.notProvided')}</bdi>
            </dd>
          </DetailList>
        )}
      </section>

      <section className="space-y-3" aria-labelledby="profile-profiles-title">
        <h3 id="profile-profiles-title" className="m-0">
          {t('profile.profilesTitle')}
        </h3>
        <Card>
          <CardContent>
            <ProfileBadges profiles={currentProfile.profiles} label={t('profile.profilesTitle')} />
          </CardContent>
        </Card>
      </section>

      <section className="space-y-3" aria-labelledby="profile-regional-title">
        <h3 id="profile-regional-title" className="m-0">
          {t('profile.regionalTitle')}
        </h3>
        <p className="m-0 text-sm text-muted-foreground">{t('profile.regionalHint')}</p>
        <DetailList>
          <dt>{t('profile.regionalDate')}</dt>
          <dd>
            <bdi>{formatDate(now)}</bdi>
          </dd>
          <dt>{t('profile.regionalTime')}</dt>
          <dd>
            <bdi>{formatTime(now)}</bdi>
          </dd>
          <dt>{t('profile.regionalCurrency')}</dt>
          <dd>
            <bdi>{formatCurrency(REGIONAL_CURRENCY_SAMPLE)}</bdi>
          </dd>
          <dt>{t('profile.regionalTimeZone')}</dt>
          <dd>
            <bdi>{REGIONAL_TIME_ZONE_LABEL}</bdi>
          </dd>
        </DetailList>
      </section>

      <LoginHistorySection loginHistoryApi={loginHistoryApi} accessToken={accessToken} />
    </div>
  );
}
