-- Matrice Profil → permissions seedée (lot 1, ticket 05 ; ADR 0021).
-- Au lot 1, seul le Profil Administrateur détient des permissions : gestion des comptes (module identity)
-- et gestion des Personnes (module person). Les autres Profils n'en détiennent aucune.
CREATE TABLE profile_permissions (
    profile varchar(50) NOT NULL,
    module varchar(100) NOT NULL,
    feature varchar(100) NOT NULL,
    action varchar(20) NOT NULL,
    CONSTRAINT pk_profile_permissions PRIMARY KEY (profile, module, feature, action),
    CONSTRAINT ck_profile_permissions_profile CHECK (profile IN (
        'ADMINISTRATEUR',
        'PERSONNEL_ADMINISTRATIF',
        'INTERVENANT',
        'ELEVE_ADHERENT',
        'PARENT_RESPONSABLE_LEGAL'
    )),
    CONSTRAINT ck_profile_permissions_module_not_blank CHECK (btrim(module) <> ''),
    CONSTRAINT ck_profile_permissions_feature_not_blank CHECK (btrim(feature) <> ''),
    CONSTRAINT ck_profile_permissions_action CHECK (action IN (
        'READ',
        'CREATE',
        'UPDATE',
        'DELETE',
        'VALIDATE',
        'EXPORT'
    ))
);

INSERT INTO profile_permissions (profile, module, feature, action) VALUES
    ('ADMINISTRATEUR', 'identity', 'account', 'READ'),
    ('ADMINISTRATEUR', 'identity', 'account', 'CREATE'),
    ('ADMINISTRATEUR', 'identity', 'account', 'UPDATE'),
    ('ADMINISTRATEUR', 'identity', 'account', 'DELETE'),
    ('ADMINISTRATEUR', 'person', 'person', 'READ'),
    ('ADMINISTRATEUR', 'person', 'person', 'CREATE');
