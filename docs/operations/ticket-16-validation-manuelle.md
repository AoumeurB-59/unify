# Validation manuelle — ticket 16 (interface Web : administration des comptes)

Mode opératoire pour vérifier, depuis la fiche d'une **Personne**, les écrans d'administration des
**Comptes utilisateur** réservés à l'Administrateur (ADR 0021, ADR 0022, ADR 0034) : invitation
d'un compte avec choix des Profils, renvoi d'une invitation en attente, consultation de l'état du
compte et de l'invitation, attribution/retrait de Profils, désactivation/réactivation, révocation
des sessions actives, suppression du compte et anonymisation RGPD de la Personne avec confirmation,
messages d'erreur métier localisés et respect de la langue/RTL. Toutes les commandes sont à lancer
depuis **Git Bash** à la racine du dépôt (`unify`).

## 0. Prérequis

1. Docker Desktop démarré (`docker info --format '{{.ServerVersion}}'`).
2. Node.js 24 et dépendances Web installées (`cd web && npm ci`).
3. Environnement local : `cp .env.example .env` (valeurs de développement uniquement).
4. Base recréée avec les migrations des tickets 10, 11 et 16 : en cas de doute,
   `docker compose down -v`.
5. Un Compte Administrateur activé (`admin.demo@example.test` en développement, voir
   `docs/operations/ticket-19-validation-manuelle.md`, ou le premier Administrateur amorcé, voir
   `docs/operations/ticket-06-validation-manuelle.md`), et un second Compte non Administrateur
   (par exemple `eleve.demo@example.test`) pour le contrôle du refus.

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

- `PersonAccountSection.test.tsx` (14 tests) : chargement du Compte utilisateur puis formulaire
  d'invitation avec choix des Profils, envoi en cours, erreurs métier d'invitation en français,
  affichage de l'état du compte, de l'invitation et des Profils, absence du renvoi quand
  l'invitation est acceptée, attribution puis retrait d'un Profil avec retour localisé, message
  lorsque tous les Profils sont déjà attribués, désactivation puis réactivation après confirmation,
  révocation des sessions actives puis suppression du compte après confirmation, erreurs `403` et
  session expirée au chargement, erreur passagère avec « Réessayer », affichage arabe RTL ;
- `PersonAnonymizeSection.test.tsx` (3 tests) : section RGPD, confirmation, succès et erreur ;
- `PersonDetailPage.test.tsx` (11 tests) : sections Compte utilisateur et Anonymisation RGPD sous
  le détail de la Personne, anonymisation après confirmation avec actualisation de la fiche ;
- `accounts/errors.test.ts` et `api/accounts.test.ts` : correspondance des erreurs métier vers les
  messages localisés et contrat de l'API des comptes.

Vérifications backend associées :

```bash
./mvnw -B -q -pl backend/app -am test \
  -Dtest=UserAccountInvitationIntegrationTest,UserAccountLifecycleIntegrationTest,IdentityIntegrationTest \
  -Dsurefire.failIfNoSpecifiedTests=false
```

## 2. Démarrer la pile et ouvrir une fiche Personne

```bash
docker compose up -d --build
docker compose ps
```

Attendre que `postgres`, `keycloak`, `mailpit`, `backend` et `web` soient `healthy`, ouvrir
http://localhost:5173, se connecter en Administrateur (MFA TOTP), puis aller sur « Personnes » et
ouvrir la fiche d'une Personne sans Compte utilisateur (ou créer la Personne si besoin, voir
`docs/operations/ticket-15-validation-manuelle.md`).

Sous le titre « Fiche de la Personne », la section « Compte utilisateur » propose le formulaire
« Inviter un Compte utilisateur ».

## 3. Inviter un Compte utilisateur

1. Le formulaire « Inviter un Compte utilisateur » affiche la légende « Profils attribués » avec
   cinq cases à cocher : Administrateur, Personnel administratif, Intervenant, Élève / Adhérent,
   Parent / Responsable légal.
2. La case « Élève / Adhérent » est **cochée et non décochable**, avec le texte « Attribué
   automatiquement et non retirable. ».
3. Cocher par exemple « Personnel administratif », puis cliquer sur « Envoyer l'invitation » : le
   bouton indique « Envoi de l'invitation… », puis la section affiche le message « Invitation
   envoyée. » et l'état du compte.
4. Un e-mail d'action arrive dans Mailpit (http://localhost:8025) pour l'adresse de la Personne ;
   le lien d'activation permet de définir le mot de passe (MFA TOTP à la première connexion pour
   les Profils à privilèges, voir `docs/operations/ticket-09-validation-manuelle.md`).

## 4. État du compte et des Profils

Après invitation, la section « Compte utilisateur » affiche :

- « État du Compte utilisateur » : « Actif » ou « Désactivé » ;
- « État de l'invitation » : « Invitation en attente » ou « Invitation acceptée » ;
- « Date de création » au format `JJ/MM/AAAA HH:MM` ;
- « Profils du Compte utilisateur » : la liste des Profils attribués, avec un bouton « Retirer »
   (libellé accessible « Retirer le Profil {profil} ») pour chaque Profil **sauf** « Élève /
   Adhérent » ;
- le formulaire « Profil à attribuer » avec une liste déroulante des Profils non encore attribués
   et le bouton « Attribuer le Profil » (message « Tous les Profils sont déjà attribués. » le cas
   échéant) ;
- les actions : « Renvoyer l'invitation » (uniquement si l'invitation est « en attente »),
   « Désactiver » ou « Réactiver le Compte utilisateur », « Révoquer les sessions actives »,
   « Supprimer le Compte utilisateur ».

Comportements attendus :

- **Attribuer un Profil** : clic sur « Attribuer le Profil » → message « Profil « {profil} »
  attribué. » ; pour un Profil à privilèges (Administrateur, Personnel administratif), Keycloak
  exige le MFA TOTP et les sessions actives sont révoquées ; les droits effectifs suivent
  immédiatement.
- **Retirer un Profil** : clic sur « Retirer » → message « Profil « {profil} » retiré. » ; les
  droits suivent immédiatement ; le Profil « Élève / Adhérent » n'a pas de bouton « Retirer ».
- **Renvoi d'invitation** : « Renvoyer l'invitation » → « Invitation renvoyée. » et nouvel e-mail
  dans Mailpit ; le bouton disparaît une fois l'invitation acceptée (une erreur `409`
  `INVITATION_ALREADY_ACCEPTED` est alors affichée : « L'invitation a déjà été acceptée. »).
- **Désactiver / Réactiver** : une boîte de dialogue « Confirmer la désactivation » demande
  confirmation (« Confirmer » / « Annuler ») ; après validation, « Compte utilisateur désactivé. »
  (état « Désactivé ») ; l'accès est coupé dans Keycloak et dans l'application. La réactivation
  affiche « Compte utilisateur réactivé. » (état « Actif »).
- **Révoquer les sessions actives** : boîte de dialogue « Confirmer la révocation des sessions »
  (« Révoquer toutes les sessions actives de ce Compte utilisateur ? La Personne devra se
  reconnecter. ») ; après validation, « Sessions actives révoquées. » ; les appels suivants de
  l'utilisateur sont refusés (`401`).
- **Supprimer le Compte utilisateur** : boîte de dialogue « Confirmer la suppression du Compte
  utilisateur » (« Supprimer définitivement ce Compte utilisateur et ses Profils ? L'accès sera
  définitivement supprimé. ») → « Compte utilisateur supprimé. » ; le compte est supprimé dans
  l'application et dans Keycloak, et le formulaire d'invitation réapparaît.

## 5. Anonymisation RGPD de la Personne

Sous la fiche, la section « Anonymisation RGPD » présente la mention « Remplace irréversiblement
l'identité et les coordonnées de la Personne par des valeurs neutres. Cette action est définitive. »
et le bouton « Anonymiser la Personne (RGPD) ».

1. Cliquer sur le bouton : dialogue « Confirmer l'anonymisation RGPD » (message « Anonymiser
   irréversiblement les données personnelles de cette Personne ? Aucune réidentification ne sera
   possible. »), boutons « Confirmer » / « Annuler ».
2. Confirmer : message « Personne anonymisée. » et la fiche est actualisée avec les valeurs
   neutres ; l'opération est irréversible et tracée (`PERSON_ANONYMIZED`) dans le journal d'audit.

## 6. Messages d'erreur métier localisés

Selon la situation, l'écran affiche le message français ou arabe correspondant :

- « Un Compte utilisateur existe déjà pour cette Personne. » (`409 ACCOUNT_ALREADY_EXISTS_FOR_PERSON`) ;
- « Cette identité est déjà liée à un autre Compte utilisateur. » (`409 ACCOUNT_CONFLICT`) ;
- « L'invitation a déjà été acceptée. » (`409 INVITATION_ALREADY_ACCEPTED`) ;
- « Ce Profil est déjà attribué au Compte utilisateur. » / « Ce Profil n'est pas attribué au Compte
  utilisateur. » ;
- « Le Profil « Élève / Adhérent » ne peut pas être retiré. » (`409 SELF_SERVICE_PROFILE_REQUIRED`) ;
- « Le Compte utilisateur est déjà désactivé. » / « Le Compte utilisateur est déjà actif. » ;
- « Le fournisseur d'identité est indisponible ; la demande n'a pas pu être traitée. » (`503
  IDENTITY_PROVIDER_UNAVAILABLE`) ;
- « Un des Profils sélectionnés est invalide. » / « Sélectionnez au moins un Profil. » ;
- « Impossible d'effectuer l'action sur le Compte utilisateur. » / « Impossible d'anonymiser la
  Personne. ».

## 7. Contrôles d'API (jeton Administrateur)

```bash
# 200 : état du Compte utilisateur (ou 404 si aucun compte)
curl -sS -H "Authorization: Bearer $TOKEN_ADMIN" \
  "http://localhost:8080/api/v1/persons/$PERSON_ID/account"

# 201 : invitation avec Profils
curl -sS -X POST "http://localhost:8080/api/v1/persons/$PERSON_ID/account" \
  -H "Authorization: Bearer $TOKEN_ADMIN" -H "Content-Type: application/json" \
  -d '{"profiles":["PERSONNEL_ADMINISTRATIF"]}'

# 200 : attribution / 204 : retrait de Profil
curl -sS -X POST "http://localhost:8080/api/v1/persons/$PERSON_ID/account/profiles" \
  -H "Authorization: Bearer $TOKEN_ADMIN" -H "Content-Type: application/json" \
  -d '{"profile":"INTERVENANT"}'
curl -sS -o /dev/null -w "%{http_code}\n" -X DELETE \
  "http://localhost:8080/api/v1/persons/$PERSON_ID/account/profiles/INTERVENANT" \
  -H "Authorization: Bearer $TOKEN_ADMIN"

# 409 SELF_SERVICE_PROFILE_REQUIRED : le Profil self-service n'est jamais retiré
curl -sS -o /tmp/self-service.json -w "%{http_code}\n" -X DELETE \
  "http://localhost:8080/api/v1/persons/$PERSON_ID/account/profiles/ELEVE_ADHERENT" \
  -H "Authorization: Bearer $TOKEN_ADMIN" && cat /tmp/self-service.json
```

Les autres contrôles d'API (désactivation/réactivation, révocation de sessions, suppression,
anonymisation, indisponibilité Keycloak) sont détaillés dans
`docs/operations/ticket-10-validation-manuelle.md` et
`docs/operations/ticket-11-validation-manuelle.md`.

## 8. Refus des Profils non Administrateurs

1. Se connecter avec un Compte non Administrateur (`eleve.demo@example.test`) : la navigation ne
   contient pas « Personnes » ; ouvrir `/personnes/{id}` affiche « Accès refusé. Cette section est
   réservée aux administrateurs. » — les sections « Compte utilisateur » et « Anonymisation RGPD »
   ne sont donc pas accessibles.
2. Côté API, avec le jeton de ce compte, les actions sur `/api/v1/persons/{id}/account*` et
   `POST /api/v1/persons/{id}/anonymize` renvoient `403 ACCESS_DENIED`.

## 9. Langue arabe et RTL

Basculer la langue en arabe : le formulaire d'invitation, l'état du compte, les dialogues de
confirmation, les messages de succès/erreur et la section RGPD s'affichent en arabe avec le sens
RTL ; les dates et heures conservent les formats français.
