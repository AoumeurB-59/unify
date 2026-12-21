import { PROFILE_CODES, type ProfileCode } from './api/profile';
import type { TranslationKey } from './i18n/translations';

export interface DashboardSection {
  profile: ProfileCode;
  titleKey: TranslationKey;
  descriptionKey: TranslationKey;
}

const SECTION_BY_PROFILE: Record<ProfileCode, Omit<DashboardSection, 'profile'>> = {
  ADMINISTRATEUR: {
    titleKey: 'dashboard.adminTitle',
    descriptionKey: 'dashboard.adminDescription',
  },
  PERSONNEL_ADMINISTRATIF: {
    titleKey: 'dashboard.staffTitle',
    descriptionKey: 'dashboard.staffDescription',
  },
  INTERVENANT: {
    titleKey: 'dashboard.teacherTitle',
    descriptionKey: 'dashboard.teacherDescription',
  },
  ELEVE_ADHERENT: {
    titleKey: 'dashboard.memberTitle',
    descriptionKey: 'dashboard.memberDescription',
  },
  PARENT_RESPONSABLE_LEGAL: {
    titleKey: 'dashboard.parentTitle',
    descriptionKey: 'dashboard.parentDescription',
  },
};

export function dashboardSections(profiles: readonly ProfileCode[]): DashboardSection[] {
  const owned = new Set(profiles);
  return PROFILE_CODES.filter((profile) => owned.has(profile)).map((profile) => ({
    profile,
    ...SECTION_BY_PROFILE[profile],
  }));
}
