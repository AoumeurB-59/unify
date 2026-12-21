import { PROFILE_LABEL_KEYS, type UserProfile } from '../api/profile';
import {
  REGIONAL_TIME_ZONE_LABEL,
  formatCurrency,
  formatDate,
  formatIsoDate,
  formatTime,
} from '../formats/formatters';
import { useI18n } from '../i18n/I18nProvider';

const REGIONAL_CURRENCY_SAMPLE = 1234.56;

export function ProfilePage({ profile }: { profile: UserProfile }) {
  const { t } = useI18n();
  const now = new Date();

  return (
    <div className="page">
      <h2>{t('profile.title')}</h2>

      <section className="page-section" aria-labelledby="profile-identity-title">
        <h3 id="profile-identity-title">{t('profile.identityTitle')}</h3>
        <dl className="details-grid">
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
        </dl>
      </section>

      <section className="page-section" aria-labelledby="profile-profiles-title">
        <h3 id="profile-profiles-title">{t('profile.profilesTitle')}</h3>
        <ul className="badge-list" aria-label={t('profile.profilesTitle')}>
          {profile.profiles.map((code) => (
            <li key={code} className="badge">
              {t(PROFILE_LABEL_KEYS[code])}
            </li>
          ))}
        </ul>
      </section>

      <section className="page-section" aria-labelledby="profile-regional-title">
        <h3 id="profile-regional-title">{t('profile.regionalTitle')}</h3>
        <p className="muted">{t('profile.regionalHint')}</p>
        <dl className="details-grid">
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
        </dl>
      </section>
    </div>
  );
}
