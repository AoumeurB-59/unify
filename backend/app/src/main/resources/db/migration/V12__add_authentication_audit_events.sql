-- Événements d'authentification Keycloak (lot 1, ticket 12 ; ADR 0030, ADR 0034).
-- Le journal d'audit accepte les connexions réussies et échouées, l'activation et la désactivation
-- du MFA, l'utilisation d'un code de secours et la réinitialisation du mot de passe.
ALTER TABLE audit_logs DROP CONSTRAINT ck_audit_logs_event_type;
ALTER TABLE audit_logs ADD CONSTRAINT ck_audit_logs_event_type CHECK (event_type IN (
    'FIRST_ADMINISTRATOR_BOOTSTRAPPED',
    'ACCESS_DENIED',
    'PERMISSION_MATRIX_UPDATED',
    'INVITATION_SENT',
    'INVITATION_RESENT',
    'INVITATION_ACCEPTED',
    'ACCOUNT_CREATED',
    'ACCOUNT_PROFILES_CHANGED',
    'ACCOUNT_DISABLED',
    'ACCOUNT_REACTIVATED',
    'ACCOUNT_SESSIONS_REVOKED',
    'ACCOUNT_DELETED',
    'PERSON_ANONYMIZED',
    'LOGIN_SUCCEEDED',
    'LOGIN_FAILED',
    'MFA_ENABLED',
    'MFA_DISABLED',
    'RECOVERY_CODE_USED',
    'PASSWORD_RESET'
));

CREATE INDEX ix_audit_logs_person_event_type
    ON audit_logs (person_pseudonym, event_type);
