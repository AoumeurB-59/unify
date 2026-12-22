# Validation manuelle — ticket 19 (jeux de données de démonstration dev/test)

Mode opératoire pour vérifier les jeux de données fictifs de démonstration (ADR 0032) : personnes,
Comptes utilisateur et Profils couvrant les cinq Profils, chargés uniquement en développement et en
test (jamais en production), sans donnée personnelle réelle dans le dépôt, chargement idempotent et
rejouable, comptes activables en développement via Keycloak et Mailpit sans secret codé.

## 1. Vérifications automatisées

```bash
./mvnw -B verify
```

Attendu — en plus des tests des tickets précédents :

- `LoadDemoDataUseCaseTest` et `DemoAccountSeedTest` : chargement des entrées avec Profil
  self-service ajouté, audit `ACCOUNT_CREATED`/`INVITATION_SENT` par l'acteur `system`, MFA TOTP
  exigé uniquement pour `ADMINISTRATEUR`/`PERSONNEL_ADMINISTRATIF`, rejeu idempotent sans appel
  Keycloak, reprise d'un compte manquant en réutilisant la Personne et le sujet Keycloak existants,
  conflit de sujet, échec d'envoi d'e-mail sans compte enregistré, validation des entrées ;
- `DemoAccountsTest`, `DemoDataRunnerTest` et `DemoDataConfigurationTest` : cinq Profils couverts,
  contacts fictifs en `@example.test` et téléphones en `+33 6 00 00 00 0X`, chargement ignoré en
  mode commande, runner enregistré uniquement sous profils `dev`/`test` avec
  `unify.demo.enabled=true` ;
- `DemoDataIntegrationTest` (Testcontainers PostgreSQL + API Admin Keycloak simulée, profil `test`) :
  cinq Personnes et cinq Comptes `PENDING` créés au démarrage, neuf attributions de Profils, aucun
  mot de passe dans les créations Keycloak, e-mails d'action `UPDATE_PASSWORD`/`VERIFY_EMAIL`,
  `CONFIGURE_TOTP` pour les deux Profils à privilèges, dix événements d'audit et chaîne valide,
  rejeu idempotent, restauration d'un compte supprimé sans doublon de Personne ni de sujet ;
- `DemoDataProductionProfileIntegrationTest` (profil `prod`, propriété activée de force) : aucune
  Personne, aucun Compte, aucun événement d'audit et aucun runner de démonstration.

## 2. Vérifier le chargement en développement

1. Repartir d'un volume vierge si besoin : `docker compose down -v`, puis
   `docker compose up -d --build` (le backend attend que Keycloak soit prêt).
2. Dans les logs du backend, attendre :
   `Données de démonstration (dev/test) chargées : 5 comptes créés, 0 déjà présents.`
3. Vérifier en base :

   ```bash
   docker compose exec -T postgres psql -U unify -d unify -c \
     "SELECT p.email, a.status, a.invitation_status, string_agg(up.profile, ',' ORDER BY up.profile) AS profils
      FROM persons p JOIN user_accounts a ON a.person_id = p.id
      JOIN user_account_profiles up ON up.user_account_id = a.id
      GROUP BY p.email, a.status, a.invitation_status ORDER BY p.email"
   ```

   Attendu : `admin.demo@example.test`, `personnel.demo@example.test`,
   `intervenant.demo@example.test`, `eleve.demo@example.test`, `parent.demo@example.test`, tous
   `ACTIVE`/`PENDING`, avec les Profils du tableau du `README.md` (les cinq Profils sont couverts).
4. Dans Mailpit (http://localhost:8025), cinq e-mails d'action sont présents, un par compte fictif.

## 3. Vérifier l'idempotence et la rejouabilité

1. Redémarrer le backend (`docker compose restart backend`) : au redémarrage, les logs indiquent
   `0 comptes créés, 5 déjà présents.` ; aucun doublon en base ni nouvel e-mail dans Mailpit.
2. Optionnel — rejeu après suppression d'un Compte (en développement uniquement) : supprimer
   `user_account_profiles` puis `user_accounts` du compte `eleve.demo@example.test`, redémarrer le
   backend ; le compte est recréé avec le même sujet Keycloak et la même Personne, sans doublon.

## 4. Se connecter avec un compte fictif (Keycloak + Mailpit)

1. Ouvrir Mailpit, ouvrir l'e-mail destiné à `admin.demo@example.test` (ou un autre profil), suivre
   le lien d'action, définir un mot de passe conforme à la politique du realm et vérifier l'e-mail.
2. Pour `admin.demo@example.test` et `personnel.demo@example.test`, activer le MFA TOTP à la
   première connexion ; pour les trois autres Profils, aucune action MFA n'est imposée.
3. Se connecter à la SPA (http://localhost:5173) et vérifier que le tableau de bord et les actions
   correspondent au Profil attribué.
4. Si le lien d'action a expiré (12 h) ou si Mailpit a été recréé (volume non persistant) alors que
   les comptes fictifs existent déjà, utiliser « Mot de passe oublié ? » sur l'écran Keycloak avec
   l'e-mail du compte fictif (l'e-mail arrive dans Mailpit) ou repartir d'un volume vierge
   (`docker compose down -v` puis `docker compose up -d --build`).

## 5. Vérifier l'absence de chargement en production

Le runner est conditionné à `@Profile({"dev", "test"})` et `unify.demo.enabled=true` (valeur par
défaut `false` dans `application.yml`) ; en profil `prod` ou sans profil, aucune donnée de
démonstration n'est chargée. Un démarrage avec `SPRING_PROFILES_ACTIVE=prod` (sans données réelles)
laisse les tables `persons`, `user_accounts` et `audit_logs` vides ; la commande
`docker compose run --rm backend --unify.bootstrap.enabled=true ...` ignore le jeu de
démonstration et crée le premier Administrateur réel.
