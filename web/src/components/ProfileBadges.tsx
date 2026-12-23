import { Badge } from '@/components/ui/badge';
import { PROFILE_LABEL_KEYS, type ProfileCode } from '../api/profile';
import { useI18n } from '../i18n/I18nProvider';

interface ProfileBadgesProps {
  profiles: readonly ProfileCode[];
  label: string;
}

export function ProfileBadges({ profiles, label }: ProfileBadgesProps) {
  const { t } = useI18n();

  return (
    <ul className="flex flex-wrap gap-2" aria-label={label}>
      {profiles.map((code) => (
        <li key={code}>
          <Badge>{t(PROFILE_LABEL_KEYS[code])}</Badge>
        </li>
      ))}
    </ul>
  );
}
