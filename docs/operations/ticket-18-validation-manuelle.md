# Validation manuelle — ticket 18 (interface Web : journal d'audit et historique de mes connexions)

Mode opératoire pour vérifier l'écran de consultation du **Journal d'audit** réservé à
l'Administrateur et l'historique des connexions propres à chaque utilisateur authentifié
(ADR 0030, ADR 0034, ADR 0022) : filtres par période, type d'événement et **Personne**, pagination,
affichage de l'acteur, de la date, du type d'événement et de la cible (**identifiant pseudonymisé**
lisible), historique de ses propres connexions dans le profil, messages localisés français/arabe,
RTL et accessibilité de base. Toutes les commandes sont à lancer depuis **Git Bash** à la racine du
dépôt (`unify`).

## 0. Prérequis

1. Docker Desktop démarré (`docker info --format '{{.ServerVersion}}'`).
2. Node.js 24 et dépendances Web installées (`cd web && npm ci`).
3. Environnement local : `cp .env.example .env` (valeurs de développement uniquement), contenant
   `UNIFY_AUTH_EVENTS_SECRET` (secret partagé Keycloak ↔ backend) et `UNIFY_AUDIT_PSEUDONYM_KEY`
   (clé HMAC de pseudonymisation).
4. Base recréée avec les migrations des tickets 07, 12 et 18 : en cas de doute,
   `docker compose down -v`.
5. Un Compte Administrateur activé (`admin.demo@example.test` en développement, voir
   `docs/operations/ticket-19-validation-manuelle.md`, ou le premier Administrateur amorcé, voir
   `docs/operations/ticket-06-validation-manuelle.md`) et, pour le contrôle du refus, un Compte non
   Administrateur (par exemple `eleve.demo@example.test`).

## 1. Vérifications automatisées

```bash
cd web
npm ci
npm run typecheck
npm run lint
npm run format:check
npm test
npm run test:e2e
```

Attendu — en plus des tests des tickets précédents :

- `AuditLogPage.test.tsx` (9 tests) : chargement puis écritures avec acteur, date, type et cible
  pseudonymisée ; filtres par période, type d'événement et Personne puis réinitialisation ; refus
  d'un identifiant de Personne non UUID et d'une période inversée sans appel d'API ; pagination ;
  journal vide ; accès refusé sans nouvel essai sur `403` ;
- `LoginHistorySection.test.tsx` (6 tests) : chargement puis historique de ses propres connexions,
  pagination avec bornes désactivées, historique vide, erreur passagère avec « Réessayer », compte
  désactivé sur `403` sans nouvel essai, libellés arabes RTL avec formats français ;
- `audit/errors.test.ts`, `audit/labels.test.ts`, `audit/period.test.ts`, `api/audit.test.ts`,
  `api/loginHistory.test.ts` : correspondance des erreurs, libellés des types d'événements,
  conversion des dates Du/Au en instants (minuit `Europe/Paris`, borne de fin exclusive au
  lendemain), contrat des API ;
- `ProfilePage.test.tsx` : présence de la section « Historique de mes connexions » sur le profil.

Vérifications backend associées :

```bash
./mvnw -B -q -pl backend/app -am test \
  -Dtest=AuditLogIntegrationTest,AuditLogTamperingIntegrationTest,ListAuditEntriesUseCaseTest,ListMyLoginHistoryUseCaseTest,LoginHistoryControllerTest,AuthenticationEventsIntegrationTest \
  -Dsurefire.failIfNoSpecifiedTests=false
```

## 2. Démarrer la pile et générer des événements

```bash
docker compose up -d --build
docker compose ps
```

Attendre que `postgres`, `keycloak`, `mailpit`, `backend` et `web` soient `healthy`. Générer des
connexions : ouvrir http://localhost:5173 et se connecter en Administrateur (MFA TOTP), puis
provoquer un échec de connexion (mot de passe erroné dans Keycloak) et une connexion réussie avec un
autre compte (`eleve.demo@example.test` par exemple, voir
`docs/operations/ticket-19-validation-manuelle.md`). Les événements du SPI Keycloak
`unify-auth-events` sont transmis au backend (`LOGIN_SUCCEEDED`, `LOGIN_FAILED`, `MFA_ENABLED`,
`MFA_DISABLED`, `RECOVERY_CODE_USED`, `PASSWORD_RESET`).

## 3. Journal d'audit (Administrateur)

1. Cliquer sur « Journal d’audit » dans la navigation (route `/audit`). Attendu : titre « Journal
   d’audit », formulaire « Filtres du journal d’audit » avec les champs :
   - « Du » et « Au » (dates) ;
   - « Type d’événement » (liste avec « Tous les types d’événement » et les libellés localisés :
     « Compte créé », « Invitation envoyée », « Connexion réussie », « Connexion échouée »,
     « Profils du compte modifiés », « Sessions du compte révoquées », « Matrice des permissions
     modifiée », « Accès refusé », etc.) ;
   - « Personne » (identifiant UUID de la Personne référencée dans le journal, avec l'indication
     correspondante) ;
   - boutons « Filtrer » et « Réinitialiser ».
2. Tableau « Écritures du journal d’audit » avec les colonnes Date, Acteur, Type d’événement,
   Cible ; la date est au format français `JJ/MM/AAAA HH:MM` ; la cible affiche l'identifiant
   pseudonymisé de la Personne (ou « Non renseignée ») et l'acteur est lisible (`ADMINISTRATEUR`,
   `keycloak`, `system`, identifiant d'utilisateur…).
3. Pagination : « Page 1 sur N — X écritures » avec « Page précédente » / « Page suivante »
   (20 écritures par page) ; appliquer un filtre revient à la première page.
4. Filtres :
   - filtrer sur un type (par exemple « Connexion réussie ») puis sur une période (Du / Au) et sur
     l'identifiant UUID d'une Personne : seules les écritures correspondantes sont affichées ;
   - une date de début postérieure à la date de fin affiche « La date de début doit précéder ou
     être égale à la date de fin. » ;
   - un identifiant de Personne qui n'est pas un UUID affiche « L’identifiant de la Personne doit
     être un UUID valide. » ;
   - ces validations se font côté client sans appel à l'API ;
   - « Réinitialiser » vide les filtres et recharge la liste complète ;
   - des critères sans résultat affichent « Aucune écriture d’audit pour ces critères. ».
5. Vérification d'API :

   ```bash
   curl -sS -H "Authorization: Bearer $TOKEN_ADMIN" \
     "http://localhost:8080/api/v1/audit-log?page=0&size=20&eventType=LOGIN_SUCCEEDED"
   curl -sS -H "Authorization: Bearer $TOKEN_ADMIN" \
     "http://localhost:8080/api/v1/audit-log?page=0&size=20&from=2026-01-01T00:00:00Z&to=2026-12-31T23:00:00Z&personId=$PERSON_ID"
   ```

   Attendu : page d'écritures (`items`, `page`, `size`, `totalElements`, `totalPages`) triées du
   plus récent au plus ancien, chaque écriture portant `occurredAt`, `actor`, `eventType`,
   `personPseudonym` (pseudonyme, jamais l'identité en clair), `correlationId` et les champs
   d'intégrité (`sequence`, `previousHash`, `hash`).

## 4. Historique de mes connexions (tout utilisateur authentifié)

1. Se connecter avec n'importe quel Compte utilisateur, puis ouvrir « Profil » (route `/profil`) :
   la section « Historique de mes connexions » affiche le tableau éponyme avec les colonnes Date
   (`JJ/MM/AAAA HH:MM`) et Événement (« Connexion réussie », « Connexion échouée », « MFA
   activée »…) et la pagination « Page 1 sur N — X événements ».
2. L'utilisateur ne voit que ses propres événements, du plus récent au plus ancien ; un autre
   utilisateur connecté voit son propre historique. L'API `GET /api/v1/me/login-history` est
   toujours bornée au sujet du jeton, sans paramètre d'utilisateur accepté.
3. Sans événement, la section affiche « Aucune connexion enregistrée. ».
4. Vérification d'API :

   ```bash
   curl -sS -H "Authorization: Bearer $TOKEN_UTILISATEUR" \
     "http://localhost:8080/api/v1/me/login-history?page=0&size=20"
   ```

   Attendu : uniquement les événements d'authentification de l'utilisateur du jeton (issus du SPI
   Keycloak), avec les mêmes formats que le journal d'audit.

## 5. Refus des Profils non Administrateurs

1. Se connecter avec un Compte non Administrateur (`eleve.demo@example.test`) : le lien
   « Journal d’audit » n'est pas présent dans la navigation ; ouvrir directement `/audit` affiche
   « Accès refusé. Le journal d’audit est réservé aux administrateurs. ».
2. Côté API, avec le jeton de ce compte, `GET /api/v1/audit-log` renvoie `403 ACCESS_DENIED` ; sans
   jeton, `401`.
3. L'historique de ses propres connexions reste, lui, accessible depuis son profil.

## 6. Langue arabe et RTL

Basculer la langue en arabe : titres, filtres, libellés des types d'événements, tableaux,
pagination, messages de validation et d'erreur s'affichent en arabe avec le sens RTL ; les dates et
heures conservent les formats français.
