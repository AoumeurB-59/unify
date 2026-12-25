import { describe, expect, it } from 'vitest';
import { AUDIT_EVENT_TYPES } from '../api/audit';
import { translate, type TranslationKey } from '../i18n/translations';
import { auditEventLabel } from './labels';

describe('libellés des types d’événements d’audit', () => {
  it('associe chaque type d’événement à une clé de traduction dédiée', () => {
    for (const eventType of AUDIT_EVENT_TYPES) {
      expect(auditEventLabel((key: TranslationKey) => key, eventType)).toBe(
        `audit.event.${eventType}`,
      );
    }
  });

  it('traduit les types d’événements en français et en arabe', () => {
    expect(auditEventLabel((key) => translate('fr', key), 'LOGIN_SUCCEEDED')).toBe(
      'Connexion réussie',
    );
    expect(auditEventLabel((key) => translate('ar', key), 'LOGIN_SUCCEEDED')).toBe(
      'نجاح تسجيل الدخول',
    );
    expect(auditEventLabel((key) => translate('fr', key), 'ACCESS_DENIED')).toBe('Accès refusé');
    expect(auditEventLabel((key) => translate('ar', key), 'ACCESS_DENIED')).toBe('رفض الوصول');
    expect(auditEventLabel((key) => translate('fr', key), 'PERSON_UPDATED')).toBe(
      'Personne modifiée',
    );
    expect(auditEventLabel((key) => translate('ar', key), 'PERSON_UPDATED')).toBe(
      'تعديل بيانات شخص',
    );
  });
});
