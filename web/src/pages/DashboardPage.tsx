import { Card, CardContent } from '@/components/ui/card';
import { EmptyState } from '@/components/patterns/empty-state';
import { PageHeader } from '@/components/patterns/page-header';
import { StatTile } from '@/components/patterns/stat-tile';
import { CalendarDaysIcon, ClockIcon, LayersIcon } from 'lucide-react';
import type { UserProfile } from '../api/profile';
import { ProfileBadges } from '../components/ProfileBadges';
import { dashboardSections } from '../dashboard';
import { formatDate, formatTime } from '../formats/formatters';
import { useI18n } from '../i18n/I18nProvider';

export function DashboardPage({ profile }: { profile: UserProfile }) {
  const { t } = useI18n();
  const now = new Date();
  const profileCodes =
    profile.profileDetails.length > 0
      ? profile.profileDetails.map((details) => details.code)
      : profile.profiles;
  const sections = dashboardSections(profileCodes);

  return (
    <div className="space-y-6">
      <PageHeader title={t('dashboard.title')} />

      <div className="space-y-1">
        <p className="m-0 text-lg font-semibold text-foreground">
          {t('dashboard.greeting', { name: profile.firstName })}
        </p>
        <p className="m-0 text-sm text-muted-foreground">{t('dashboard.subtitle')}</p>
      </div>

      <div className="grid gap-4 sm:grid-cols-2">
        <StatTile
          label={t('dashboard.todayLabel')}
          value={formatDate(now)}
          icon={<CalendarDaysIcon />}
        />
        <StatTile
          label={t('dashboard.parisTimeLabel')}
          value={formatTime(now)}
          icon={<ClockIcon />}
        />
      </div>

      <section className="space-y-3" aria-labelledby="dashboard-profiles-title">
        <h3 id="dashboard-profiles-title" className="m-0">
          {t('dashboard.profilesTitle')}
        </h3>
        <Card>
          <CardContent>
            <ProfileBadges
              profiles={profile.profiles}
              profileDetails={profile.profileDetails}
              label={t('dashboard.profilesTitle')}
            />
          </CardContent>
        </Card>
      </section>

      <section className="space-y-3" aria-labelledby="dashboard-spaces-title">
        <h3 id="dashboard-spaces-title" className="m-0">
          {t('dashboard.spacesTitle')}
        </h3>
        {sections.length === 0 ? (
          <EmptyState icon={<LayersIcon />} title={t('dashboard.noSpaces')} />
        ) : (
          <div className="grid grid-cols-[repeat(auto-fit,minmax(16rem,1fr))] gap-4">
            {sections.map((section) => (
              <article
                key={section.profile}
                className="flex flex-col gap-2 rounded-xl border border-border bg-card p-5 text-card-foreground shadow-sm"
                aria-labelledby={`space-${section.profile}`}
              >
                <h4 id={`space-${section.profile}`} className="m-0">
                  {t(section.titleKey)}
                </h4>
                <p className="m-0 text-sm text-muted-foreground">{t(section.descriptionKey)}</p>
              </article>
            ))}
          </div>
        )}
      </section>
    </div>
  );
}
