-- Étend la langue des demandes de changement d'e-mail à l'anglais (ADR 0044, ticket 02).
-- La migration appliquée V17 n'est pas modifiée : seule la contrainte de langue est remplacée.
ALTER TABLE email_change_requests DROP CONSTRAINT ck_email_change_requests_language;
ALTER TABLE email_change_requests
    ADD CONSTRAINT ck_email_change_requests_language CHECK (language IN ('fr', 'ar', 'en'));
