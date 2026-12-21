#!/bin/sh
# Crée le rôle applicatif PostgreSQL non superutilisateur (ADR 0030) avec son mot de passe lu dans
# l'environnement (APP_DB_PASSWORD). Exécuté une seule fois, à l'initialisation d'un volume neuf.
set -eu
psql -v ON_ERROR_STOP=1 --username "$POSTGRES_USER" --dbname "$POSTGRES_DB" \
  -v app_password="$APP_DB_PASSWORD" <<'EOSQL'
SELECT format('CREATE ROLE unify_app LOGIN PASSWORD %L NOSUPERUSER', :'app_password')
WHERE NOT EXISTS (SELECT FROM pg_roles WHERE rolname = 'unify_app')\gexec
EOSQL
