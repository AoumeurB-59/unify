import { Badge } from '@/components/ui/badge';
import type { ComponentProps } from 'react';
import { PROFILE_LABEL_KEYS, type ProfileCode } from '../api/profile';
import { useI18n } from '../i18n/I18nProvider';

type ProfileBadgeVariant = NonNullable<ComponentProps<typeof Badge>['variant']>;

export const PROFILE_BADGE_VARIANTS: Record<ProfileCode, ProfileBadgeVariant> = {
  ADMINISTRATEUR: 'primary',
  PERSONNEL_ADMINISTRATIF: 'warning',
  INTERVENANT: 'info',
  ELEVE_ADHERENT: 'success',
  PARENT_RESPONSABLE_LEGAL: 'danger',
};

export function ProfileBadge({ profile }: { profile: ProfileCode }) {
  const { t } = useI18n();
  return <Badge variant={PROFILE_BADGE_VARIANTS[profile]}>{t(PROFILE_LABEL_KEYS[profile])}</Badge>;
}

interface ProfileBadgesProps {
  profiles: readonly ProfileCode[];
  label: string;
}

export function ProfileBadges({ profiles, label }: ProfileBadgesProps) {
  return (
    <ul className="flex flex-wrap gap-2" aria-label={label}>
      {profiles.map((code) => (
        <li key={code}>
          <ProfileBadge profile={code} />
        </li>
      ))}
    </ul>
  );
}
