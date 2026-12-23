import type { UserProfile } from '../api/profile';
import { ProfileBadges } from '../components/ProfileBadges';
import { dashboardSections } from '../dashboard';
import { formatDate, formatTime } from '../formats/formatters';
import { useI18n } from '../i18n/I18nProvider';

export function DashboardPage({ profile }: { profile: UserProfile }) {
  const { t } = useI18n();
  const now = new Date();
  const sections = dashboardSections(profile.profiles);

  return (
    <div className="space-y-5">
      <h2>{t('dashboard.title')}</h2>
      <p className="text-lg font-semibold">
        {t('dashboard.greeting', { name: profile.firstName })}
      </p>
      <p className="text-sm text-muted-foreground">{t('dashboard.subtitle')}</p>

      <dl className="my-4 flex flex-wrap gap-x-8 gap-y-2 rounded-xl border border-border bg-card px-4 py-3">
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

      <section className="mt-7 space-y-3" aria-labelledby="dashboard-profiles-title">
        <h3 id="dashboard-profiles-title">{t('dashboard.profilesTitle')}</h3>
        <ProfileBadges profiles={profile.profiles} label={t('dashboard.profilesTitle')} />
      </section>

      <section className="mt-7 space-y-3" aria-labelledby="dashboard-spaces-title">
        <h3 id="dashboard-spaces-title">{t('dashboard.spacesTitle')}</h3>
        {sections.length === 0 ? (
          <p className="text-sm text-muted-foreground">{t('dashboard.noSpaces')}</p>
        ) : (
          <div className="grid grid-cols-[repeat(auto-fit,minmax(16rem,1fr))] gap-4">
            {sections.map((section) => (
              <article
                key={section.profile}
                className="rounded-xl border border-border bg-card p-5"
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
