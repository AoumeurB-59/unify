-- Profils administrables en base (ADR 0043, ADR 0044, ticket 04).
-- La table profiles porte les cinq Profils intégrés (codes conservés, libellés trilingues,
-- couleurs de badge et règle MFA) ainsi que les futurs Profils personnalisés.
CREATE TABLE profiles (
    code varchar(50) NOT NULL,
    name_fr varchar(80) NOT NULL,
    name_ar varchar(80) NOT NULL,
    name_en varchar(80) NOT NULL,
    description_fr varchar(500),
    description_ar varchar(500),
    description_en varchar(500),
    color varchar(20) NOT NULL DEFAULT 'neutral',
    mfa_required boolean NOT NULL DEFAULT true,
    created_at timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT pk_profiles PRIMARY KEY (code),
    CONSTRAINT ck_profiles_code_format CHECK (code ~ '^[A-Z0-9_]+$'),
    CONSTRAINT ck_profiles_name_fr_not_blank CHECK (btrim(name_fr) <> ''),
    CONSTRAINT ck_profiles_name_ar_not_blank CHECK (btrim(name_ar) <> ''),
    CONSTRAINT ck_profiles_name_en_not_blank CHECK (btrim(name_en) <> ''),
    CONSTRAINT ck_profiles_color CHECK (color IN (
        'neutral',
        'primary',
        'info',
        'success',
        'warning',
        'danger'
    )),
    CONSTRAINT ck_profiles_description_fr_not_blank CHECK (
        description_fr IS NULL OR btrim(description_fr) <> ''
    ),
    CONSTRAINT ck_profiles_description_ar_not_blank CHECK (
        description_ar IS NULL OR btrim(description_ar) <> ''
    ),
    CONSTRAINT ck_profiles_description_en_not_blank CHECK (
        description_en IS NULL OR btrim(description_en) <> ''
    )
);

-- Unicité du nom par langue, insensible à la casse et aux espaces de début et de fin.
CREATE UNIQUE INDEX uq_profiles_name_fr_norm ON profiles (lower(btrim(name_fr)));
CREATE UNIQUE INDEX uq_profiles_name_ar_norm ON profiles (lower(btrim(name_ar)));
CREATE UNIQUE INDEX uq_profiles_name_en_norm ON profiles (lower(btrim(name_en)));

INSERT INTO profiles (
    code, name_fr, name_ar, name_en, color, mfa_required
) VALUES
    ('ADMINISTRATEUR', 'Administrateur', 'مسؤول', 'Administrator', 'primary', true),
    ('PERSONNEL_ADMINISTRATIF', 'Personnel administratif', 'الطاقم الإداري', 'Administrative staff', 'warning', true),
    ('INTERVENANT', 'Intervenant', 'متدخل', 'Instructor', 'info', false),
    ('ELEVE_ADHERENT', 'Élève / Adhérent', 'تلميذ / منخرط', 'Student / Member', 'success', false),
    ('PARENT_RESPONSABLE_LEGAL', 'Parent / Responsable légal', 'ولي الأمر / المسؤول القانوني', 'Parent / Legal guardian', 'danger', false);

GRANT SELECT, INSERT, UPDATE, DELETE ON TABLE profiles TO unify_app;

-- Les Profils ne sont plus limités aux cinq codes intégrés : les contraintes CHECK sont
-- remplacées par des clés étrangères vers profiles(code). Les attributions empêchent la
-- suppression d'un Profil porté (RESTRICT), les permissions de la matrice suivent le Profil
-- supprimé (CASCADE) et l'historique de la matrice reste volontairement sans clé étrangère.
ALTER TABLE user_account_profiles DROP CONSTRAINT ck_user_account_profiles_profile;
ALTER TABLE user_account_profiles
    ADD CONSTRAINT fk_user_account_profiles_profile FOREIGN KEY (profile)
        REFERENCES profiles (code) ON DELETE RESTRICT;

ALTER TABLE profile_permissions DROP CONSTRAINT ck_profile_permissions_profile;
ALTER TABLE profile_permissions
    ADD CONSTRAINT fk_profile_permissions_profile FOREIGN KEY (profile)
        REFERENCES profiles (code) ON DELETE CASCADE;

ALTER TABLE permission_matrix_changes DROP CONSTRAINT ck_permission_matrix_changes_profile;

-- Permissions protégées de gestion des Profils, accordées initialement au seul Administrateur.
INSERT INTO profile_permissions (profile, module, feature, action) VALUES
    ('ADMINISTRATEUR', 'identity', 'profile', 'READ'),
    ('ADMINISTRATEUR', 'identity', 'profile', 'CREATE'),
    ('ADMINISTRATEUR', 'identity', 'profile', 'UPDATE'),
    ('ADMINISTRATEUR', 'identity', 'profile', 'DELETE');

-- Événements d'audit des mutations de Profils.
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
    'DESIGN_SYSTEM_FONT_DELETED',
    'PROFILE_CREATED',
    'PROFILE_UPDATED',
    'PROFILE_DELETED'
));
