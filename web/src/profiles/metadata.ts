import type { ProfileCode, ProfileColor, ProfileDetails } from '../api/profile';
import type { Language } from '../i18n/translations';

export type ProfileMetadataByCode = ReadonlyMap<ProfileCode, ProfileDetails>;

export function indexProfiles(profiles: readonly ProfileDetails[]): ProfileMetadataByCode {
  const byCode = new Map<ProfileCode, ProfileDetails>();
  for (const profile of profiles) {
    byCode.set(profile.code, profile);
  }
  return byCode;
}

function nonBlank(value: string | null | undefined): string | null {
  if (value === null || value === undefined) {
    return null;
  }
  const trimmed = value.trim();
  return trimmed.length > 0 ? value : null;
}

/** Libellé localisé d'un Profil, avec repli sur son code si le catalogue est indisponible. */
export function profileDisplayName(
  metadata: ProfileDetails | undefined,
  code: ProfileCode,
  language: Language,
): string {
  if (metadata === undefined) {
    return code;
  }
  const name =
    language === 'ar' ? metadata.nameAr : language === 'en' ? metadata.nameEn : metadata.nameFr;
  return nonBlank(name) ?? code;
}

/** Description dans la langue active, sinon française, sinon aucune. */
export function profileDisplayDescription(
  metadata: ProfileDetails | undefined,
  language: Language,
): string | null {
  if (metadata === undefined) {
    return null;
  }
  const active =
    language === 'ar'
      ? metadata.descriptionAr
      : language === 'en'
        ? metadata.descriptionEn
        : metadata.descriptionFr;
  return nonBlank(active) ?? nonBlank(metadata.descriptionFr);
}

export function profileLabel(
  metadataByCode: ProfileMetadataByCode,
  code: ProfileCode,
  language: Language,
): string {
  return profileDisplayName(metadataByCode.get(code), code, language);
}

export function profileColor(metadata: ProfileDetails | undefined): ProfileColor {
  return metadata?.color ?? 'neutral';
}
