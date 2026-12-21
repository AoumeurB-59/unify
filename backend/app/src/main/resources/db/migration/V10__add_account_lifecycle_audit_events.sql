-- Gestion des Profils et cycle de vie du Compte utilisateur (lot 1, ticket 10 ; ADR 0021, ADR 0030, ADR 0034).
-- Le journal d'audit accepte la création de compte, le changement de Profils, la désactivation,
-- la réactivation et la révocation des sessions actives.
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
    'ACCOUNT_SESSIONS_REVOKED'
));
