-- Journal d'audit append-only à chaîne de hachage (lot 1, ticket 07 ; ADR 0027, ADR 0030).
-- Chaque entrée porte l'acteur, la date, le type d'événement, la Personne référencée par
-- identifiant pseudonymisé, la corrélation et le hachage chaîné à l'entrée précédente.
--
-- Le rôle PostgreSQL applicatif dédié (unify_app, non superutilisateur) ne dispose que de SELECT
-- et INSERT sur cette table : UPDATE, DELETE et TRUNCATE échouent au niveau des droits.

-- Le rôle est créé avec LOGIN par le script d'initialisation PostgreSQL (provisionnement du mot de
-- passe hors migration). Sur une base déjà initialisée sans ce rôle, il est créé ici sans LOGIN
-- afin que les droits puissent être attribués.
DO $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'unify_app') THEN
        EXECUTE 'CREATE ROLE unify_app NOLOGIN';
    END IF;
END
$$;

CREATE TABLE audit_logs (
    id uuid NOT NULL DEFAULT gen_random_uuid(),
    sequence bigint GENERATED ALWAYS AS IDENTITY,
    occurred_at timestamptz NOT NULL,
    actor varchar(320) NOT NULL,
    event_type varchar(64) NOT NULL,
    person_pseudonym varchar(64),
    correlation_id varchar(64) NOT NULL,
    details jsonb NOT NULL DEFAULT '{}'::jsonb,
    previous_hash char(64),
    entry_hash char(64) NOT NULL,
    CONSTRAINT pk_audit_logs PRIMARY KEY (id),
    CONSTRAINT uq_audit_logs_sequence UNIQUE (sequence),
    CONSTRAINT ck_audit_logs_actor_not_blank CHECK (btrim(actor) <> ''),
    CONSTRAINT ck_audit_logs_event_type CHECK (event_type IN (
        'FIRST_ADMINISTRATOR_BOOTSTRAPPED',
        'ACCESS_DENIED'
    )),
    CONSTRAINT ck_audit_logs_correlation_not_blank CHECK (btrim(correlation_id) <> ''),
    CONSTRAINT ck_audit_logs_entry_hash_format CHECK (entry_hash ~ '^[0-9a-f]{64}$'),
    CONSTRAINT ck_audit_logs_previous_hash_format CHECK (
        previous_hash IS NULL OR previous_hash ~ '^[0-9a-f]{64}$'
    )
);

CREATE INDEX ix_audit_logs_occurred_at ON audit_logs (occurred_at);
CREATE INDEX ix_audit_logs_event_type ON audit_logs (event_type);
CREATE INDEX ix_audit_logs_person_pseudonym ON audit_logs (person_pseudonym);

-- Droits du rôle applicatif : lecture et ajout sur le journal d'audit uniquement, DML complet sur
-- les autres tables existantes, et mêmes droits par défaut pour les tables des migrations futures.
GRANT USAGE ON SCHEMA public TO unify_app;
GRANT SELECT, INSERT, UPDATE, DELETE ON TABLE
    persons, user_accounts, user_account_profiles, profile_permissions
    TO unify_app;
GRANT USAGE, SELECT ON ALL SEQUENCES IN SCHEMA public TO unify_app;
ALTER DEFAULT PRIVILEGES IN SCHEMA public
    GRANT SELECT, INSERT, UPDATE, DELETE ON TABLES TO unify_app;
ALTER DEFAULT PRIVILEGES IN SCHEMA public
    GRANT USAGE, SELECT ON SEQUENCES TO unify_app;

REVOKE ALL PRIVILEGES ON TABLE audit_logs FROM PUBLIC;
GRANT SELECT, INSERT ON TABLE audit_logs TO unify_app;
