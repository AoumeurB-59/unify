import { Card, CardContent } from '@/components/ui/card';
import { EmptyState } from '@/components/patterns/empty-state';
import { PageHeader } from '@/components/patterns/page-header';
import { StatTile } from '@/components/patterns/stat-tile';
import { CalendarDaysIcon, ClockIcon, LayersIcon } from 'lucide-react';
import type { UserProfile } from '../api/profile';
import { ProfileBadge, ProfileBadges } from '../components/ProfileBadges';
import { dashboardCustomProfileCodes, dashboardSections } from '../dashboard';
import { formatDate, formatTime } from '../formats/formatters';
import { useI18n } from '../i18n/I18nProvider';
import { indexProfiles, profileColor, profileDisplayDescription } from '../profiles/metadata';

export function DashboardPage({ profile }: { profile: UserProfile }) {
  const { t, language } = useI18n();
  const now = new Date();
  const profileCodes = profile.profiles;
  const sections = dashboardSections(profileCodes);
  const customProfileCodes = dashboardCustomProfileCodes(profileCodes);
  const metadataByCode = indexProfiles(profile.profileDetails);
  const hasSpaces = sections.length > 0 || customProfileCodes.length > 0;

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
        {!hasSpaces ? (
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
            {customProfileCodes.map((code) => {
              const metadata = metadataByCode.get(code);
              const description =
                profileDisplayDescription(metadata, language) ??
                t('dashboard.customProfileDescription');
              const headingId = `space-custom-${code}`;
              return (
                <article
                  key={`custom-${code}`}
                  data-profile-kind="custom"
                  data-profile-color={profileColor(metadata)}
                  className="flex flex-col gap-2 rounded-xl border border-border bg-card p-5 text-card-foreground shadow-sm"
                  aria-labelledby={headingId}
                >
                  <h4 id={headingId} className="m-0">
                    <ProfileBadge code={code} metadata={metadata} />
                  </h4>
                  <p className="m-0 text-sm text-muted-foreground">{description}</p>
                </article>
              );
            })}
          </div>
        )}
      </section>
    </div>
  );
}
