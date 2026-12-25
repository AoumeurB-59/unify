-- Marqueur d'anonymisation persistant sur les Personnes et événement d'audit de modification
-- self-service (ADR 0027, ADR 0030).
ALTER TABLE persons ADD COLUMN anonymized boolean NOT NULL DEFAULT false;

-- Reprise des Personnes déjà anonymisées avant l'introduction du marqueur : reconnaissance de leurs
-- valeurs neutres posées par l'anonymisation (nom et prénom « Anonymisé », date 1900-01-01, e-mail
-- aléatoire anonyme et téléphone effacé).
UPDATE persons
SET anonymized = true
WHERE last_name = 'Anonymisé'
  AND first_name = 'Anonymisé'
  AND birth_date = DATE '1900-01-01'
  AND email LIKE 'anonyme-%@anonyme.invalid'
  AND phone IS NULL;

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
    'PERSON_UPDATED',
    'LOGIN_SUCCEEDED',
    'LOGIN_FAILED',
    'MFA_ENABLED',
    'MFA_DISABLED',
    'RECOVERY_CODE_USED',
    'PASSWORD_RESET'
));
