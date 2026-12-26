-- Demandes de changement d'e-mail en attente de vérification (ADR 0040, ticket 02) et événements
-- d'audit associés. Au plus une demande par Personne ; l'adresse cible est normalisée et unique
-- parmi les demandes en attente. Seule l'empreinte SHA-256 du jeton (généré par le worker) est
-- conservée, jamais le jeton. La durée de vie est de 24 heures : les demandes expirées sont
-- supprimées (purge opportuniste et traitement périodique du worker).
CREATE TABLE email_change_requests (
    id uuid NOT NULL DEFAULT gen_random_uuid(),
    person_id uuid NOT NULL,
    new_email varchar(320) NOT NULL,
    language varchar(5) NOT NULL,
    requested_by varchar(255) NOT NULL,
    channel varchar(20) NOT NULL,
    token_hash char(64),
    created_at timestamptz NOT NULL,
    expires_at timestamptz NOT NULL,
    CONSTRAINT pk_email_change_requests PRIMARY KEY (id),
    CONSTRAINT fk_email_change_requests_person FOREIGN KEY (person_id)
        REFERENCES persons (id) ON DELETE CASCADE,
    CONSTRAINT uq_email_change_requests_person_id UNIQUE (person_id),
    CONSTRAINT uq_email_change_requests_new_email UNIQUE (new_email),
    CONSTRAINT ck_email_change_requests_new_email_normalized CHECK (
        new_email = lower(btrim(new_email)) AND btrim(new_email) <> ''
    ),
    CONSTRAINT ck_email_change_requests_language CHECK (language IN ('fr', 'ar')),
    CONSTRAINT ck_email_change_requests_channel CHECK (channel IN ('SELF_SERVICE', 'ADMINISTRATION')),
    CONSTRAINT ck_email_change_requests_requested_by_not_blank CHECK (btrim(requested_by) <> ''),
    CONSTRAINT ck_email_change_requests_token_hash_format CHECK (
        token_hash IS NULL OR token_hash ~ '^[0-9a-f]{64}$'
    ),
    CONSTRAINT ck_email_change_requests_expires_after_created CHECK (expires_at > created_at)
);

CREATE INDEX ix_email_change_requests_token_hash ON email_change_requests (token_hash);
CREATE INDEX ix_email_change_requests_expires_at ON email_change_requests (expires_at);

GRANT SELECT, INSERT, UPDATE, DELETE ON TABLE email_change_requests TO unify_app;

-- Les événements d'audit du changement d'e-mail ne contiennent jamais de valeur d'adresse.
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
    'PERSON_EMAIL_CHANGE_REQUESTED',
    'PERSON_EMAIL_CHANGE_CANCELLED',
    'LOGIN_SUCCEEDED',
    'LOGIN_FAILED',
    'MFA_ENABLED',
    'MFA_DISABLED',
    'RECOVERY_CODE_USED',
    'PASSWORD_RESET'
));
