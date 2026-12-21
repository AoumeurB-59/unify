-- Consultation du journal d'audit réservée à l'Administrateur au lot 1 (ADR 0030, ticket 07).
INSERT INTO profile_permissions (profile, module, feature, action)
VALUES ('ADMINISTRATEUR', 'identity', 'audit', 'READ');
