-- Comptes utilisateur et Profils cumulables (lot 1, ticket 05 ; ADR 0021, ADR 0022).
-- Le Compte utilisateur est rattaché à une Personne (au plus un compte par Personne) et lié au sujet Keycloak sub.
-- Aucune qualité n'est stockée sur la Personne ; les Profils sont portés par le compte.
CREATE TABLE user_accounts (
    id uuid NOT NULL DEFAULT gen_random_uuid(),
    person_id uuid NOT NULL,
    subject varchar(255) NOT NULL,
    status varchar(20) NOT NULL,
    invitation_status varchar(20) NOT NULL,
    created_at timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT pk_user_accounts PRIMARY KEY (id),
    CONSTRAINT fk_user_accounts_person FOREIGN KEY (person_id) REFERENCES persons (id),
    CONSTRAINT uq_user_accounts_person_id UNIQUE (person_id),
    CONSTRAINT uq_user_accounts_subject UNIQUE (subject),
    CONSTRAINT ck_user_accounts_subject_not_blank CHECK (btrim(subject) <> ''),
    CONSTRAINT ck_user_accounts_status CHECK (status IN ('ACTIVE', 'DISABLED')),
    CONSTRAINT ck_user_accounts_invitation_status CHECK (invitation_status IN ('PENDING', 'ACCEPTED'))
);

CREATE TABLE user_account_profiles (
    user_account_id uuid NOT NULL,
    profile varchar(50) NOT NULL,
    CONSTRAINT pk_user_account_profiles PRIMARY KEY (user_account_id, profile),
    CONSTRAINT fk_user_account_profiles_account FOREIGN KEY (user_account_id) REFERENCES user_accounts (id) ON DELETE CASCADE,
    CONSTRAINT ck_user_account_profiles_profile CHECK (profile IN (
        'ADMINISTRATEUR',
        'PERSONNEL_ADMINISTRATIF',
        'INTERVENANT',
        'ELEVE_ADHERENT',
        'PARENT_RESPONSABLE_LEGAL'
    ))
);
