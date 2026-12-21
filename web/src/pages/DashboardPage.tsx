import { PROFILE_LABEL_KEYS, type UserProfile } from '../api/profile';
import { dashboardSections } from '../dashboard';
import { formatDate, formatTime } from '../formats/formatters';
import { useI18n } from '../i18n/I18nProvider';

export function DashboardPage({ profile }: { profile: UserProfile }) {
  const { t } = useI18n();
  const now = new Date();
  const sections = dashboardSections(profile.profiles);

  return (
    <div className="page">
      <h2>{t('dashboard.title')}</h2>
      <p className="lead">{t('dashboard.greeting', { name: profile.firstName })}</p>
      <p className="muted">{t('dashboard.subtitle')}</p>

      <dl className="dashboard-meta">
        <div>
          <dt>{t('dashboard.todayLabel')}</dt>
          <dd>
            <bdi>{formatDate(now)}</bdi>
          </dd>
        </div>
        <div>
          <dt>{t('dashboard.parisTimeLabel')}</dt>
          <dd>
            <bdi>{formatTime(now)}</bdi>
          </dd>
        </div>
      </dl>

      <section className="page-section" aria-labelledby="dashboard-profiles-title">
        <h3 id="dashboard-profiles-title">{t('dashboard.profilesTitle')}</h3>
        <ul className="badge-list" aria-label={t('dashboard.profilesTitle')}>
          {profile.profiles.map((code) => (
            <li key={code} className="badge">
              {t(PROFILE_LABEL_KEYS[code])}
            </li>
          ))}
        </ul>
      </section>

      <section className="page-section" aria-labelledby="dashboard-spaces-title">
        <h3 id="dashboard-spaces-title">{t('dashboard.spacesTitle')}</h3>
        {sections.length === 0 ? (
          <p className="muted">{t('dashboard.noSpaces')}</p>
        ) : (
          <div className="card-grid">
            {sections.map((section) => (
              <article
                key={section.profile}
                className="card"
                aria-labelledby={`space-${section.profile}`}
              >
                <h4 id={`space-${section.profile}`}>{t(section.titleKey)}</h4>
                <p>{t(section.descriptionKey)}</p>
              </article>
            ))}
          </div>
        )}
      </section>
    </div>
  );
}
