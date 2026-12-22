-- Outbox transactionnelle, file de jobs du worker et tables soumises à la rétention de 6 mois
-- (lot 1, ticket 13 ; ADR 0019, ADR 0027, ADR 0036).
--
-- La table `jobs` porte à la fois les événements de domaine publiés par l'adaptateur outbox dans la
-- transaction du cas d'usage et les files de jobs consommées par le worker Spring Boot séparé.
-- L'unicité de (type, idempotency_key) protège contre les doublons et rend la mise en file
-- idempotente ; les colonnes attempts/max_attempts bornent les reprises après erreur.

CREATE TABLE jobs (
    id uuid NOT NULL DEFAULT gen_random_uuid(),
    type varchar(100) NOT NULL,
    idempotency_key varchar(255) NOT NULL,
    payload jsonb NOT NULL DEFAULT '{}'::jsonb,
    status varchar(20) NOT NULL DEFAULT 'PENDING',
    attempts integer NOT NULL DEFAULT 0,
    max_attempts integer NOT NULL DEFAULT 5,
    scheduled_at timestamptz NOT NULL DEFAULT now(),
    lock_expires_at timestamptz,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now(),
    completed_at timestamptz,
    last_error text,
    CONSTRAINT pk_jobs PRIMARY KEY (id),
    CONSTRAINT uq_jobs_type_idempotency_key UNIQUE (type, idempotency_key),
    CONSTRAINT ck_jobs_type_not_blank CHECK (btrim(type) <> ''),
    CONSTRAINT ck_jobs_idempotency_key_not_blank CHECK (btrim(idempotency_key) <> ''),
    CONSTRAINT ck_jobs_status CHECK (status IN ('PENDING', 'RUNNING', 'SUCCEEDED', 'FAILED')),
    CONSTRAINT ck_jobs_attempts CHECK (attempts >= 0 AND attempts <= max_attempts),
    CONSTRAINT ck_jobs_max_attempts CHECK (max_attempts > 0)
);

CREATE INDEX ix_jobs_status_scheduled_at ON jobs (status, scheduled_at);
CREATE INDEX ix_jobs_type ON jobs (type);

-- Historique des connexions (authentification) conservé 6 mois (ADR 0027). Les entrées
-- antérieures à six mois sont purgées par le traitement périodique du worker.
CREATE TABLE connection_history (
    id uuid NOT NULL DEFAULT gen_random_uuid(),
    occurred_at timestamptz NOT NULL,
    actor varchar(320) NOT NULL,
    event_type varchar(64) NOT NULL,
    person_pseudonym varchar(64),
    correlation_id varchar(64) NOT NULL,
    details jsonb NOT NULL DEFAULT '{}'::jsonb,
    CONSTRAINT pk_connection_history PRIMARY KEY (id),
    CONSTRAINT ck_connection_history_actor_not_blank CHECK (btrim(actor) <> ''),
    CONSTRAINT ck_connection_history_event_type_not_blank CHECK (btrim(event_type) <> ''),
    CONSTRAINT ck_connection_history_correlation_not_blank CHECK (btrim(correlation_id) <> '')
);

CREATE INDEX ix_connection_history_occurred_at ON connection_history (occurred_at);
CREATE INDEX ix_connection_history_person_pseudonym ON connection_history (person_pseudonym);

-- Journaux techniques persistés (erreurs applicatives, traces structurées) conservés 6 mois
-- (ADR 0027) ; les entrées antérieures à six mois sont purgées par le worker.
CREATE TABLE technical_logs (
    id uuid NOT NULL DEFAULT gen_random_uuid(),
    occurred_at timestamptz NOT NULL,
    level varchar(16) NOT NULL,
    logger varchar(255) NOT NULL,
    message text NOT NULL,
    trace_id varchar(64),
    details jsonb NOT NULL DEFAULT '{}'::jsonb,
    CONSTRAINT pk_technical_logs PRIMARY KEY (id),
    CONSTRAINT ck_technical_logs_level CHECK (level IN (
        'TRACE',
        'DEBUG',
        'INFO',
        'WARN',
        'ERROR'
    )),
    CONSTRAINT ck_technical_logs_logger_not_blank CHECK (btrim(logger) <> ''),
    CONSTRAINT ck_technical_logs_message_not_blank CHECK (btrim(message) <> '')
);

CREATE INDEX ix_technical_logs_occurred_at ON technical_logs (occurred_at);

GRANT SELECT, INSERT, UPDATE, DELETE ON TABLE
    jobs, connection_history, technical_logs
    TO unify_app;
