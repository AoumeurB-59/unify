-- Historique des modifications de la matrice Profil → permissions (lot 1, ticket 08 ; ADR 0021).
-- Chaque modification (attribution ou retrait d'une permission à un Profil) porte l'état
-- avant/après, l'auteur (sujet Keycloak et Personne pseudonymisée) et la date.
CREATE TABLE permission_matrix_changes (
    id uuid NOT NULL DEFAULT gen_random_uuid(),
    sequence bigint GENERATED ALWAYS AS IDENTITY,
    occurred_at timestamptz NOT NULL,
    actor varchar(320) NOT NULL,
    person_pseudonym varchar(64) NOT NULL,
    profile varchar(50) NOT NULL,
    module varchar(100) NOT NULL,
    feature varchar(100) NOT NULL,
    action varchar(20) NOT NULL,
    granted_before boolean NOT NULL,
    granted_after boolean NOT NULL,
    CONSTRAINT pk_permission_matrix_changes PRIMARY KEY (id),
    CONSTRAINT uq_permission_matrix_changes_sequence UNIQUE (sequence),
    CONSTRAINT ck_permission_matrix_changes_actor_not_blank CHECK (btrim(actor) <> ''),
    CONSTRAINT ck_permission_matrix_changes_pseudonym_not_blank CHECK (btrim(person_pseudonym) <> ''),
    CONSTRAINT ck_permission_matrix_changes_profile CHECK (profile IN (
        'ADMINISTRATEUR',
        'PERSONNEL_ADMINISTRATIF',
        'INTERVENANT',
        'ELEVE_ADHERENT',
        'PARENT_RESPONSABLE_LEGAL'
    )),
    CONSTRAINT ck_permission_matrix_changes_module_not_blank CHECK (btrim(module) <> ''),
    CONSTRAINT ck_permission_matrix_changes_feature_not_blank CHECK (btrim(feature) <> ''),
    CONSTRAINT ck_permission_matrix_changes_action CHECK (action IN (
        'READ',
        'CREATE',
        'UPDATE',
        'DELETE',
        'VALIDATE',
        'EXPORT'
    )),
    CONSTRAINT ck_permission_matrix_changes_state_changed CHECK (granted_before <> granted_after)
);

CREATE INDEX ix_permission_matrix_changes_occurred_at ON permission_matrix_changes (occurred_at);
CREATE INDEX ix_permission_matrix_changes_profile ON permission_matrix_changes (profile);

-- Historique en ajout seul, comme le journal d'audit : le rôle applicatif ne dispose que de
-- SELECT et INSERT (ni UPDATE, ni DELETE, ni TRUNCATE).
REVOKE ALL PRIVILEGES ON TABLE permission_matrix_changes FROM PUBLIC;
REVOKE ALL PRIVILEGES ON TABLE permission_matrix_changes FROM unify_app;
GRANT SELECT, INSERT ON TABLE permission_matrix_changes TO unify_app;

-- Autorise le nouvel événement d'audit de modification de la matrice des permissions.
ALTER TABLE audit_logs DROP CONSTRAINT ck_audit_logs_event_type;
ALTER TABLE audit_logs ADD CONSTRAINT ck_audit_logs_event_type CHECK (event_type IN (
    'FIRST_ADMINISTRATOR_BOOTSTRAPPED',
    'ACCESS_DENIED',
    'PERMISSION_MATRIX_UPDATED'
));
