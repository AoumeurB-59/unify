# Validation manuelle — ticket 15 (interface Web : administration des Personnes)

Mode opératoire pour vérifier les écrans d'administration des **Personnes** réservés à
l'Administrateur (ADR 0001, ADR 0021, ADR 0022) : liste paginée avec recherche par nom, prénom ou
e-mail, formulaire de création validé avec messages localisés (français/arabe), fiche détaillée,
respect de la langue, du sens RTL et de l'accessibilité de base, et refus des autres Profils.
Toutes les commandes sont à lancer depuis **Git Bash** à la racine du dépôt (`unify`).

## 0. Prérequis

1. Docker Desktop démarré (`docker info --format '{{.ServerVersion}}'`).
2. Node.js 24 et dépendances Web installées (`cd web && npm ci`).
3. Environnement local : `cp .env.example .env` (valeurs de développement uniquement).
4. Un Compte Administrateur activé (`admin.demo@example.test` en développement via le jeu de
   démonstration, voir `docs/operations/ticket-19-validation-manuelle.md`, ou le premier
   Administrateur amorcé, voir `docs/operations/ticket-06-validation-manuelle.md`) et, pour le
   contrôle du refus, un Compte non Administrateur (par exemple `eleve.demo@example.test`).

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

- `PersonsPage.test.tsx` (9 tests) : état de chargement puis liste paginée (Nom, Prénom, Date de
  naissance, E-mail, Téléphone, Actions), recherche par nom/prénom/e-mail et retour à la première
  page, soumission par la touche Entrée, pagination précédente/suivante, ouverture de la fiche,
  lancement de la création, états vides (liste et recherche), erreur passagère avec « Réessayer »,
  accès refusé sans nouvel essai sur `403`, libellés arabes RTL avec données et formats français ;
- `PersonCreatePage.test.tsx` (12 tests) : champs obligatoires, messages de validation localisés,
  effacement d'une erreur dès modification, e-mail invalide et date de naissance future refusés,
  création avec valeurs normalisées puis navigation vers la fiche, bouton désactivé pendant
  l'envoi, téléphone vide omis, e-mail déjà existant (`409`), erreurs de validation serveur par
  champ, accès refusé/session expirée, navigation clavier, affichage arabe RTL ;
- `PersonDetailPage.test.tsx` (11 tests) : chargement puis fiche détaillée, téléphone absent
  « Non renseigné », retour à la liste, introuvable/mal formé, erreur passagère avec « Réessayer »,
  `403`/`401`, présence des sections Compte utilisateur et Anonymisation RGPD, anonymisation après
  confirmation, arabe RTL ;
- `validation.test.ts` et `api/persons.test.ts` : règles de validation (longueurs, e-mail, date de
  naissance) et contrat d'API (pagination, recherche, création, fiche) ;
- `npm run test:e2e` : parcours rapides sur le build de prévisualisation avec API interceptée
  (dont la navigation « Personnes » visible pour un Administrateur).

Vérifications backend associées :

```bash
./mvnw -B -q -pl backend/app -am test \
  -Dtest=PersonIntegrationTest -Dsurefire.failIfNoSpecifiedTests=false
```

## 2. Démarrer la pile et se connecter

```bash
docker compose up -d --build
docker compose ps
```

Attendre que `postgres`, `keycloak`, `mailpit` et `backend` soient `healthy`, puis ouvrir
http://localhost:5173 et se connecter en Administrateur. Le lien « Personnes » apparaît dans la
navigation principale.

## 3. Liste, recherche et pagination

1. Cliquer sur « Personnes » (route `/personnes`). Attendu : titre « Personnes », tableau « Liste
   des Personnes » avec les colonnes Nom, Prénom, Date de naissance, E-mail, Téléphone, Actions ;
   dates au format `JJ/MM/AAAA` ; bouton « Créer une Personne ».
2. Saisir un nom, un prénom ou un fragment d'e-mail dans « Rechercher par nom, prénom ou e-mail »
   puis cliquer sur « Rechercher » (ou valider avec Entrée). Attendu : la liste est filtrée
   (insensible à la casse sur le nom, le prénom ou l'e-mail) ; une recherche sans résultat affiche
   « Aucune Personne ne correspond à votre recherche. » ; une liste vide affiche « Aucune Personne
   enregistrée. ».
3. Pagination : 20 Personnes par page (« Page 1 sur N — X Personnes ») ; les boutons « Page
   précédente » / « Page suivante » sont désactivés aux bornes.
4. Changer la langue en arabe : libellés arabes, sens RTL, mais les dates et téléphones restent aux
   formats français.

## 4. Création d'une Personne

1. Cliquer sur « Créer une Personne » (route `/personnes/nouvelle`).
2. Soumettre le formulaire vide : messages obligatoires localisés sous chaque champ (Nom, Prénom,
   Date de naissance, E-mail) et message d'alerte « Le formulaire contient des erreurs. » ; le
   focus reste utilisable au clavier.
3. Saisir un e-mail invalide ou une date de naissance future : messages « Adresse e-mail invalide. »
   et « Date de naissance invalide. ».
4. Saisir un e-mail déjà utilisé par une Personne existante : message « Une Personne avec cet
   e-mail existe déjà. » (HTTP `409`).
5. Saisir des valeurs valides (`Nom`, `Prénom`, `Date de naissance` au format `AAAA-MM-JJ` dans le
   sélecteur de date, `E-mail`, `Téléphone (facultatif)`), puis cliquer sur « Créer la Personne » :
   le bouton indique « Création… » pendant l'appel puis la SPA navigue vers la fiche de la Personne
   créée (`/personnes/{id}`).

## 5. Fiche détaillée

Sur la route `/personnes/{id}` : titre « Fiche de la Personne », détail Nom, Prénom, Date de
naissance (`JJ/MM/AAAA`), E-mail, Téléphone (« Non renseigné » si absent), bouton « Retour à la
liste ». La fiche porte en plus les sections « Compte utilisateur » (voir
`docs/operations/ticket-16-validation-manuelle.md`) et « Anonymisation RGPD ».

## 6. Vérifications d'API (jeton Administrateur)

```bash
curl -sS -H "Authorization: Bearer $TOKEN_ADMIN" \
  "http://localhost:8080/api/v1/persons?page=0&size=20&search=dupont"

# 201 : Personne créée
curl -sS -X POST http://localhost:8080/api/v1/persons \
  -H "Authorization: Bearer $TOKEN_ADMIN" -H "Content-Type: application/json" \
  -d '{"lastName":"Dupont","firstName":"Claire","birthDate":"1994-06-12","email":"claire.dupont@example.test"}'

# 400 VALIDATION_ERROR (champs invalides)
curl -sS -X POST http://localhost:8080/api/v1/persons \
  -H "Authorization: Bearer $TOKEN_ADMIN" -H "Content-Type: application/json" \
  -d '{"lastName":"","firstName":"Claire","birthDate":"2999-01-01","email":"invalide"}'

# 409 PERSON_EMAIL_ALREADY_EXISTS
curl -sS -X POST http://localhost:8080/api/v1/persons \
  -H "Authorization: Bearer $TOKEN_ADMIN" -H "Content-Type: application/json" \
  -d '{"lastName":"Dupont","firstName":"Autre","birthDate":"1994-06-12","email":"claire.dupont@example.test"}'

# 200 / 404
curl -sS -H "Authorization: Bearer $TOKEN_ADMIN" http://localhost:8080/api/v1/persons/$PERSON_ID
curl -sS -o /dev/null -w "%{http_code}\n" -H "Authorization: Bearer $TOKEN_ADMIN" \
  http://localhost:8080/api/v1/persons/00000000-0000-0000-0000-000000000000
```

Attendu : `page` (à partir de 0), `size` de 1 à 100 (défaut 20), `search` insensible à la casse sur
nom, prénom et e-mail ; `201` avec la Personne créée ; `400 VALIDATION_ERROR` avec le détail par
champ ; `409 PERSON_EMAIL_ALREADY_EXISTS` ; `404 PERSON_NOT_FOUND`.

## 7. Refus des Profils non Administrateurs

1. Se connecter avec un Compte non Administrateur (par exemple `eleve.demo@example.test`) :
   le lien « Personnes » n'est pas présent dans la navigation ; ouvrir directement
   `/personnes` ou `/personnes/{id}` affiche « Accès refusé. Cette section est réservée aux
   administrateurs. ».
2. Côté API, avec le jeton de ce compte :

   ```bash
   curl -sS -o /dev/null -w "%{http_code}\n" -H "Authorization: Bearer $TOKEN_NON_ADMIN" \
     "http://localhost:8080/api/v1/persons"
   curl -sS -o /dev/null -w "%{http_code}\n" -X POST http://localhost:8080/api/v1/persons \
     -H "Authorization: Bearer $TOKEN_NON_ADMIN" -H "Content-Type: application/json" \
     -d '{"lastName":"Test","firstName":"Test","birthDate":"1990-01-01","email":"test.nonadmin@example.test"}'
   ```

   Attendu : `403 ACCESS_DENIED` sur chaque appel, aucune Personne créée.
   Sans jeton : `401`.
