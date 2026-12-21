-- Schéma Personne (lot 1, ticket 04) : identité civile et coordonnées, sans aucune qualité stockée (ADR 0001).
CREATE TABLE persons (
    id uuid NOT NULL DEFAULT gen_random_uuid(),
    last_name varchar(200) NOT NULL,
    first_name varchar(200) NOT NULL,
    birth_date date NOT NULL,
    email varchar(320) NOT NULL,
    phone varchar(40),
    created_at timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT pk_persons PRIMARY KEY (id),
    CONSTRAINT uq_persons_email UNIQUE (email),
    CONSTRAINT ck_persons_last_name_not_blank CHECK (btrim(last_name) <> ''),
    CONSTRAINT ck_persons_first_name_not_blank CHECK (btrim(first_name) <> ''),
    CONSTRAINT ck_persons_email_normalized CHECK (email = lower(btrim(email)))
);

CREATE INDEX ix_persons_last_name_first_name ON persons (last_name, first_name);
