import type { ProfileCode } from './api/profile';
import type { TranslationKey } from './i18n/translations';

export interface DashboardSection {
  profile: ProfileCode;
  titleKey: TranslationKey;
  descriptionKey: TranslationKey;
}

/**
 * Espaces fonctionnels associés aux cinq Profils intégrés. Les Profils personnalisés n'ont pas
 * d'espace fonctionnel dédié (ADR 0043). Les codes proviennent du catalogue servi par l'API.
 */
const BUILT_IN_SECTIONS: Readonly<Record<string, Omit<DashboardSection, 'profile'>>> = {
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

export function dashboardSections(profileCodes: readonly ProfileCode[]): DashboardSection[] {
  const owned = new Set(profileCodes);
  const sections: DashboardSection[] = [];
  for (const [code, section] of Object.entries(BUILT_IN_SECTIONS)) {
    if (owned.has(code)) {
      sections.push({ profile: code, ...section });
    }
  }
  return sections;
}

export function isBuiltInProfileCode(code: ProfileCode): boolean {
  return Object.prototype.hasOwnProperty.call(BUILT_IN_SECTIONS, code);
}

/** Profils personnalisés détenus, sans doublon et dans l'ordre des Profils du compte. */
export function dashboardCustomProfileCodes(profileCodes: readonly ProfileCode[]): ProfileCode[] {
  const seen = new Set<ProfileCode>();
  const codes: ProfileCode[] = [];
  for (const code of profileCodes) {
    if (!isBuiltInProfileCode(code) && !seen.has(code)) {
      seen.add(code);
      codes.push(code);
    }
  }
  return codes;
}
