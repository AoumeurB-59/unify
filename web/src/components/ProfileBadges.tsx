import { Badge } from '@/components/ui/badge';
import type { ComponentProps } from 'react';
import type { ProfileCode, ProfileDetails } from '../api/profile';
import { useI18n } from '../i18n/I18nProvider';
import { indexProfiles, profileColor, profileDisplayName } from '../profiles/metadata';

type BadgeVariant = NonNullable<ComponentProps<typeof Badge>['variant']>;

export interface ProfileBadgeProps {
  code: ProfileCode;
  metadata?: ProfileDetails;
}

export function ProfileBadge({ code, metadata }: ProfileBadgeProps) {
  const { language } = useI18n();
  const label = profileDisplayName(metadata, code, language);
  const variant: BadgeVariant = profileColor(metadata);
  return <Badge variant={variant}>{label}</Badge>;
}

interface ProfileBadgesProps {
  profiles: readonly ProfileCode[];
  label: string;
  profileDetails?: readonly ProfileDetails[];
}

export function ProfileBadges({ profiles, label, profileDetails = [] }: ProfileBadgesProps) {
  const byCode = indexProfiles(profileDetails);
  return (
    <ul className="flex flex-wrap gap-2" aria-label={label}>
      {profiles.map((code) => (
        <li key={code}>
          <ProfileBadge code={code} metadata={byCode.get(code)} />
        </li>
      ))}
    </ul>
  );
}
