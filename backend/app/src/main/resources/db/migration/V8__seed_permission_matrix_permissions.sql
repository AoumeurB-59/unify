-- Consultation et modification de la matrice des permissions réservées à l'Administrateur au lot 1 (ADR 0021, ticket 08).
INSERT INTO profile_permissions (profile, module, feature, action) VALUES
    ('ADMINISTRATEUR', 'identity', 'permission-matrix', 'READ'),
    ('ADMINISTRATEUR', 'identity', 'permission-matrix', 'UPDATE');
