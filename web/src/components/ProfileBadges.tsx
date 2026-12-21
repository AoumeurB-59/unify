import { PROFILE_LABEL_KEYS, type ProfileCode } from '../api/profile';
import { useI18n } from '../i18n/I18nProvider';

interface ProfileBadgesProps {
  profiles: readonly ProfileCode[];
  label: string;
}

export function ProfileBadges({ profiles, label }: ProfileBadgesProps) {
  const { t } = useI18n();

  return (
    <ul className="badge-list" aria-label={label}>
      {profiles.map((code) => (
        <li key={code} className="badge">
          {t(PROFILE_LABEL_KEYS[code])}
        </li>
      ))}
    </ul>
  );
}
