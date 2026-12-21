-- Invitation d'un Compte utilisateur et acceptation par l'invité (lot 1, ticket 09 ; ADR 0021, ADR 0030).
-- Le journal d'audit accepte les événements d'invitation envoyée, renvoyée et acceptée.
ALTER TABLE audit_logs DROP CONSTRAINT ck_audit_logs_event_type;
ALTER TABLE audit_logs ADD CONSTRAINT ck_audit_logs_event_type CHECK (event_type IN (
    'FIRST_ADMINISTRATOR_BOOTSTRAPPED',
    'ACCESS_DENIED',
    'PERMISSION_MATRIX_UPDATED',
    'INVITATION_SENT',
    'INVITATION_RESENT',
    'INVITATION_ACCEPTED'
));
