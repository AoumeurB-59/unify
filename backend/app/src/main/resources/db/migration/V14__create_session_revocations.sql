-- Révocation des sessions actives (lots 1, ADR 0034) : instant de révocation par sujet Keycloak.
-- Un jeton d'accès émis avant cet instant est refusé (401) même si sa signature reste valide,
-- afin que la révocation à distance coupe l'accès immédiatement.
CREATE TABLE session_revocations (
    subject varchar(255) NOT NULL,
    revoked_at timestamptz NOT NULL,
    CONSTRAINT pk_session_revocations PRIMARY KEY (subject)
);
