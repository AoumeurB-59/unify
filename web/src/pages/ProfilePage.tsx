import { Card, CardContent } from '@/components/ui/card';
import { PageHeader } from '@/components/patterns/page-header';
import type { ReactNode } from 'react';
import type { LoginHistoryApi } from '../api/loginHistory';
import type { UserProfile } from '../api/profile';
import { LoginHistorySection } from '../components/LoginHistorySection';
import { ProfileBadges } from '../components/ProfileBadges';
import {
  REGIONAL_TIME_ZONE_LABEL,
  formatCurrency,
  formatDate,
  formatIsoDate,
  formatTime,
} from '../formats/formatters';
import { useI18n } from '../i18n/I18nProvider';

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
  loginHistoryApi: LoginHistoryApi;
  accessToken: string;
}

export function ProfilePage({ profile, loginHistoryApi, accessToken }: ProfilePageProps) {
  const { t } = useI18n();
  const now = new Date();

  return (
    <div className="space-y-6">
      <PageHeader title={t('profile.title')} />

      <section className="space-y-3" aria-labelledby="profile-identity-title">
        <h3 id="profile-identity-title" className="m-0">
          {t('profile.identityTitle')}
        </h3>
        <DetailList>
          <dt>{t('profile.lastName')}</dt>
          <dd>{profile.lastName}</dd>
          <dt>{t('profile.firstName')}</dt>
          <dd>{profile.firstName}</dd>
          <dt>{t('profile.birthDate')}</dt>
          <dd>
            <bdi>{formatIsoDate(profile.birthDate)}</bdi>
          </dd>
          <dt>{t('profile.email')}</dt>
          <dd>
            <bdi>{profile.email}</bdi>
          </dd>
        </DetailList>
      </section>

      <section className="space-y-3" aria-labelledby="profile-profiles-title">
        <h3 id="profile-profiles-title" className="m-0">
          {t('profile.profilesTitle')}
        </h3>
        <Card>
          <CardContent>
            <ProfileBadges profiles={profile.profiles} label={t('profile.profilesTitle')} />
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
