#!/usr/bin/env node
// Jeu de données de performance dédié (hors code de production) : 5 000 Personnes et deux comptes
// prêts à l'emploi (un non privilégié sans MFA obligatoire, un Administrateur) sur la pile Compose
// réelle. Valeurs jetables locales uniquement ; aucun secret réel.
import { spawnSync } from 'node:child_process';
import { readFileSync } from 'node:fs';
import { dirname, resolve } from 'node:path';
import { fileURLToPath } from 'node:url';

const ROOT = resolve(dirname(fileURLToPath(import.meta.url)), '..');
const ENV_FILE = resolve(ROOT, 'e2e.env');
const MEMBER_EMAIL = 'perf.eleve@example.test';
const ADMIN_EMAIL = 'perf.admin@example.test';
const PASSWORD = 'Phrase-de-passe-Unify-2026!';

function parseEnvFile(content) {
  const values = {};
  for (const rawLine of content.split(/\r?\n/)) {
    const line = rawLine.trim();
    if (line.length === 0 || line.startsWith('#')) {
      continue;
    }
    const separator = line.indexOf('=');
    if (separator < 1) {
      continue;
    }
    const key = line.slice(0, separator).trim();
    let value = line.slice(separator + 1).trim();
    if (
      (value.startsWith('"') && value.endsWith('"')) ||
      (value.startsWith("'") && value.endsWith("'"))
    ) {
      value = value.slice(1, -1);
    }
    values[key] = value;
  }
  return values;
}

const env = parseEnvFile(readFileSync(ENV_FILE, 'utf8'));
const KEYCLOAK_URL = env.KEYCLOAK_PUBLIC_URL ?? 'http://localhost:8180';
const REALM = 'unify';

async function keycloakAdminToken() {
  const response = await fetch(`${KEYCLOAK_URL}/realms/master/protocol/openid-connect/token`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/x-www-form-urlencoded' },
    body: new URLSearchParams({
      grant_type: 'password',
      client_id: 'admin-cli',
      username: env.KEYCLOAK_ADMIN_USERNAME ?? 'admin',
      password: env.KEYCLOAK_ADMIN_PASSWORD ?? 'change-me-e2e-local',
    }),
  });
  if (!response.ok) {
    throw new Error(`Jeton admin Keycloak indisponible (HTTP ${String(response.status)})`);
  }
  const body = await response.json();
  if (typeof body.access_token !== 'string') {
    throw new Error('Réponse de jeton admin Keycloak invalide');
  }
  return body.access_token;
}

async function keycloakRequest(path, token, init = {}) {
  return fetch(`${KEYCLOAK_URL}${path}`, {
    ...init,
    headers: {
      Authorization: `Bearer ${token}`,
      ...(init.body === undefined ? {} : { 'Content-Type': 'application/json' }),
      ...(init.headers ?? {}),
    },
  });
}

async function findUserByEmail(token, email) {
  const response = await keycloakRequest(
    `/admin/realms/${REALM}/users?email=${encodeURIComponent(email)}&exact=true`,
    token,
  );
  if (!response.ok) {
    throw new Error(`Recherche Keycloak impossible (HTTP ${String(response.status)})`);
  }
  const users = await response.json();
  return Array.isArray(users) && users.length > 0 ? users[0] : null;
}

async function ensureReadyUser(token, { email, firstName, lastName }) {
  let user = await findUserByEmail(token, email);
  if (user === null) {
    const created = await keycloakRequest(`/admin/realms/${REALM}/users`, token, {
      method: 'POST',
      body: JSON.stringify({
        username: email,
        email,
        firstName,
        lastName,
        enabled: true,
        emailVerified: true,
        requiredActions: [],
      }),
    });
    if (created.status !== 201) {
      throw new Error(`Création Keycloak impossible pour ${email} (HTTP ${String(created.status)})`);
    }
    user = await findUserByEmail(token, email);
  }
  if (user === null || typeof user.id !== 'string') {
    throw new Error(`Utilisateur Keycloak introuvable après création : ${email}`);
  }
  const subject = user.id;
  if (!/^[0-9a-f-]+$/i.test(subject)) {
    throw new Error('Sujet Keycloak inattendu');
  }
  const normalized = {
    ...user,
    enabled: true,
    emailVerified: true,
    requiredActions: [],
  };
  const updated = await keycloakRequest(`/admin/realms/${REALM}/users/${subject}`, token, {
    method: 'PUT',
    body: JSON.stringify(normalized),
  });
  if (!updated.ok) {
    throw new Error(`Mise à jour Keycloak impossible pour ${email} (HTTP ${String(updated.status)})`);
  }
  const password = await keycloakRequest(
    `/admin/realms/${REALM}/users/${subject}/reset-password`,
    token,
    {
      method: 'PUT',
      body: JSON.stringify({ type: 'password', value: PASSWORD, temporary: false }),
    },
  );
  if (!password.ok) {
    throw new Error(`Mot de passe Keycloak refusé pour ${email} (HTTP ${String(password.status)})`);
  }
  return subject;
}

function runSql(sql) {
  const result = spawnSync(
    'docker',
    [
      'compose',
      '--env-file',
      'e2e.env',
      'exec',
      '-T',
      'postgres',
      'psql',
      '-v',
      'ON_ERROR_STOP=1',
      '-U',
      env.POSTGRES_USER ?? 'unify',
      '-d',
      env.POSTGRES_DB ?? 'unify',
      '-c',
      sql,
    ],
    { cwd: ROOT, encoding: 'utf8' },
  );
  if (result.error !== undefined) {
    throw result.error;
  }
  if (result.status !== 0) {
    throw new Error(`psql a échoué (code ${String(result.status)}) : ${result.stderr ?? ''}`);
  }
  if (result.stdout.trim().length > 0) {
    console.log(result.stdout.trim());
  }
}

async function main() {
  const token = await keycloakAdminToken();
  const memberSubject = await ensureReadyUser(token, {
    email: MEMBER_EMAIL,
    firstName: 'Élève',
    lastName: 'Perf',
  });
  const adminSubject = await ensureReadyUser(token, {
    email: ADMIN_EMAIL,
    firstName: 'Admin',
    lastName: 'Perf',
  });

  const sql = `
INSERT INTO persons (id, last_name, first_name, birth_date, email)
SELECT gen_random_uuid(),
       'Perf' || lpad(g::text, 5, '0'),
       'Personne' || lpad(g::text, 5, '0'),
       DATE '1980-01-01' + ((g * 37) % 12000),
       'perf.person.' || lpad(g::text, 5, '0') || '@example.test'
FROM generate_series(1, 5000) AS g
ON CONFLICT (email) DO NOTHING;

INSERT INTO persons (id, last_name, first_name, birth_date, email) VALUES
  ('aaaaaaaa-0000-0000-0000-000000000001', 'Perf', 'Élève', DATE '1990-01-01', '${MEMBER_EMAIL}'),
  ('aaaaaaaa-0000-0000-0000-000000000002', 'Perf', 'Admin', DATE '1980-01-01', '${ADMIN_EMAIL}')
ON CONFLICT (email) DO NOTHING;

INSERT INTO user_accounts (id, person_id, subject, status, invitation_status)
SELECT 'bbbbbbbb-0000-0000-0000-000000000001', p.id, '${memberSubject}', 'ACTIVE', 'ACCEPTED'
FROM persons p WHERE p.email = '${MEMBER_EMAIL}'
ON CONFLICT (person_id) DO UPDATE
SET subject = EXCLUDED.subject, status = 'ACTIVE', invitation_status = 'ACCEPTED';

INSERT INTO user_accounts (id, person_id, subject, status, invitation_status)
SELECT 'bbbbbbbb-0000-0000-0000-000000000002', p.id, '${adminSubject}', 'ACTIVE', 'ACCEPTED'
FROM persons p WHERE p.email = '${ADMIN_EMAIL}'
ON CONFLICT (person_id) DO UPDATE
SET subject = EXCLUDED.subject, status = 'ACTIVE', invitation_status = 'ACCEPTED';

INSERT INTO user_account_profiles (user_account_id, profile)
SELECT a.id, 'ELEVE_ADHERENT' FROM user_accounts a
JOIN persons p ON p.id = a.person_id
WHERE p.email IN ('${MEMBER_EMAIL}', '${ADMIN_EMAIL}')
ON CONFLICT DO NOTHING;

INSERT INTO user_account_profiles (user_account_id, profile)
SELECT a.id, 'ADMINISTRATEUR' FROM user_accounts a
JOIN persons p ON p.id = a.person_id
WHERE p.email = '${ADMIN_EMAIL}'
ON CONFLICT DO NOTHING;

DELETE FROM session_revocations WHERE subject IN ('${memberSubject}', '${adminSubject}');

SELECT (SELECT count(*) FROM persons WHERE email LIKE 'perf.person.%@example.test') AS personnes_perf,
       (SELECT count(*) FROM user_accounts a JOIN persons p ON p.id = a.person_id
        WHERE p.email IN ('${MEMBER_EMAIL}', '${ADMIN_EMAIL}')) AS comptes_perf;
`;
  runSql(sql);
  console.log(
    `Seed performance prêt : ${MEMBER_EMAIL} (Élève / Adhérent, sans MFA) et ${ADMIN_EMAIL} (Administrateur).`,
  );
}

main().catch((error) => {
  console.error(error instanceof Error ? error.message : String(error));
  process.exitCode = 1;
});
