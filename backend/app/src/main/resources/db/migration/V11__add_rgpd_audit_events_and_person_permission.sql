-- Suppression de Compte utilisateur et anonymisation RGPD d'une Personne (lot 1, ticket 11 ; ADR 0027, ADR 0030).
-- Le journal d'audit accepte la suppression définitive d'un Compte utilisateur et l'anonymisation
-- irréversible d'une Personne ; l'Administrateur détient la permission d'anonymisation (effacement RGPD).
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
    'PERSON_ANONYMIZED'
));

INSERT INTO profile_permissions (profile, module, feature, action)
VALUES ('ADMINISTRATEUR', 'person', 'person', 'DELETE');
