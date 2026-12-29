import { Alert, AlertDescription } from '@/components/ui/alert';
import { Button } from '@/components/ui/button';
import { Card, CardContent } from '@/components/ui/card';
import { PageHeader } from '@/components/patterns/page-header';
import { useState, type ReactNode } from 'react';
import type { LoginHistoryApi } from '../api/loginHistory';
import type { ProfileApi, UserProfile } from '../api/profile';
import { LoginHistorySection } from '../components/LoginHistorySection';
import { PersonEditableForm, type EditablePersonUpdate } from '../components/PersonEditableForm';
import { ProfileBadges } from '../components/ProfileBadges';
import { ProfileEmailSection } from '../components/ProfileEmailSection';
import {
  REGIONAL_TIME_ZONE_LABEL,
  formatCurrency,
  formatDate,
  formatIsoDate,
  formatTime,
} from '../formats/formatters';
import { useI18n } from '../i18n/I18nProvider';
import { mapUpdateProfileError } from '../persons/errors';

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
  const [success, setSuccess] = useState(false);

  function startEditing() {
    setSuccess(false);
    setEditing(true);
  }

  function cancelEditing() {
    setEditing(false);
  }

  function applyProfileUpdate(updated: UserProfile) {
    setLocalProfile({ source: profile, value: updated });
    onProfileUpdated(updated);
  }

  async function saveProfile(update: EditablePersonUpdate) {
    const updated = await profileApi.updateMyPerson(accessToken, update);
    applyProfileUpdate(updated);
    setEditing(false);
    setSuccess(true);
  }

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

        {editing ? (
          <>
            <DetailList>
              <dt>{t('profile.email')}</dt>
              <dd>
                <bdi>{currentProfile.email}</bdi>
              </dd>
            </DetailList>
            <p className="m-0 text-sm text-muted-foreground">{t('profile.readOnlyHint')}</p>
            <PersonEditableForm
              initialValues={{
                lastName: currentProfile.lastName,
                firstName: currentProfile.firstName,
                birthDate: currentProfile.birthDate,
                phone: currentProfile.phone ?? '',
              }}
              formLabel={t('profile.editFormLabel')}
              saveLabel={t('profile.save')}
              savingLabel={t('profile.saving')}
              mapError={mapUpdateProfileError}
              onSubmit={saveProfile}
              onCancel={cancelEditing}
            />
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

      <ProfileEmailSection
        profile={currentProfile}
        profileApi={profileApi}
        accessToken={accessToken}
        onProfileUpdated={applyProfileUpdate}
      />

      <section className="space-y-3" aria-labelledby="profile-profiles-title">
        <h3 id="profile-profiles-title" className="m-0">
          {t('profile.profilesTitle')}
        </h3>
        <Card>
          <CardContent>
            <ProfileBadges
              profiles={currentProfile.profiles}
              profileDetails={currentProfile.profileDetails}
              label={t('profile.profilesTitle')}
            />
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
