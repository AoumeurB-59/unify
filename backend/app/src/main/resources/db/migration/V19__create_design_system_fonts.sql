-- Polices administrées du design system (ticket 01 du lot polices).
-- Seules les polices importées sont stockées en base : les polices livrées restent embarquées dans
-- le build Web. Le contenu binaire est un fichier .woff2, l'empreinte SHA-256 et la taille sont
-- calculées par le serveur. Aucune mise à jour en place : suppression puis réimport.
CREATE TABLE design_system_fonts (
    key varchar(100) NOT NULL,
    label varchar(100) NOT NULL,
    category varchar(16) NOT NULL,
    file_content bytea NOT NULL,
    sha256 char(64) NOT NULL,
    byte_size integer NOT NULL,
    created_at timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT pk_design_system_fonts PRIMARY KEY (key),
    CONSTRAINT ck_design_system_fonts_key_format CHECK (key ~ '^[a-z0-9][a-z0-9-]*$'),
    CONSTRAINT ck_design_system_fonts_label_not_blank CHECK (btrim(label) <> ''),
    CONSTRAINT ck_design_system_fonts_category
        CHECK (category IN ('latin', 'arabic', 'mono')),
    CONSTRAINT ck_design_system_fonts_content_not_empty CHECK (octet_length(file_content) > 0),
    CONSTRAINT ck_design_system_fonts_sha256_format CHECK (sha256 ~ '^[0-9a-f]{64}$'),
    CONSTRAINT ck_design_system_fonts_byte_size CHECK (byte_size > 0)
);

CREATE UNIQUE INDEX uq_design_system_fonts_label_lower ON design_system_fonts (lower(label));

-- Les privilèges par défaut de V5 accordent UPDATE aux nouvelles tables : on les retire pour
-- respecter l'absence de mise à jour en place des polices.
REVOKE ALL PRIVILEGES ON TABLE design_system_fonts FROM unify_app;
GRANT SELECT, INSERT, DELETE ON TABLE design_system_fonts TO unify_app;

-- Événements d'audit des mutations du catalogue de polices.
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
    'PASSWORD_RESET',
    'DESIGN_SYSTEM_THEME_IMPORTED',
    'DESIGN_SYSTEM_THEME_DELETED',
    'DESIGN_SYSTEM_DEFAULT_THEME_CHANGED',
    'DESIGN_SYSTEM_FONT_UPLOADED',
    'DESIGN_SYSTEM_FONT_DELETED'
));
