# Validation manuelle — Profils administrables et anglais (lot 2, ticket 07)

Mode opératoire et résultats réels de validation du chantier `profils-administrables-et-anglais`
(ADR 0043 et ADR 0044) sur la pile Docker Compose locale du dépôt Unify : Profils administrables
en base (création trilingue, matrice dynamique, garde-fous, suppression et repli sur le code dans
l'historique, MFA par Profil), permissions effectives et navigation/actions Web pilotées par elles,
anglais comme troisième langue (Web, connexion Keycloak, e-mails de changement d'e-mail) et
formats régionaux français conservés en anglais. Toutes les commandes sont à lancer depuis **Git
Bash** à la racine du dépôt (`unify`).

Les résultats ci-dessous ont été observés le **2026-12-29** sur la pile locale de développement
déjà reconstruite et lancée sur `develop` (`3d9160c`) — aucun `docker compose
up/down/build/restart` n'a été exécuté pendant la validation. Services `healthy` : `postgres`,
`keycloak`, `mailpit`, `backend` (8080), `worker` (8081), `web` (5173), plus l'observabilité.

## 0. Prérequis, migrations et état de départ

1. Vérifier la santé des services :

   ```bash
   docker compose ps
   curl -fsS http://localhost:8080/api/v1/health   # {"status":"UP"}
   curl -fsS -o /dev/null -w '%{http_code}\n' http://localhost:5173/   # 200
   ```

2. Vérifier les migrations appliquées dans les journaux du backend (lecture seule) :

   ```bash
   docker compose logs backend 2>&1 | grep -iE "Migrating schema|Successfully applied"
   ```

   Extrait observé :

   ```text
   Current version of schema "public": 19
   Migrating schema "public" to version "20 - create profiles and profile permissions"
   Migrating schema "public" to version "21 - extend email change requests language to english"
   Successfully applied 2 migrations to schema "public", now at version v21
   ```

3. Jeton d'administration pour les appels API : obtenir un jeton d'accès du compte de démonstration
   `admin.demo@example.test` par la procédure d'impersonation Keycloak décrite dans
   [`web-design-system-validation-manuelle.md`](web-design-system-validation-manuelle.md) §6.1
   (jeton `admin-cli` du realm `master` → `POST /admin/realms/unify/users/{id}/impersonation` →
   flux Authorization Code + PKCE S256 du client public `unify-web`). Les jetons ne sont pas
   consignés ici ; les commandes ci-dessous utilisent `$TOKEN_ADMIN`.

4. État initial des cinq **Profils intégrés** (`GET /api/v1/profiles` avec `$TOKEN_ADMIN`) :

   ```text
   ADMINISTRATEUR:1:primary:true | PERSONNEL_ADMINISTRATIF:1:warning:true |
   INTERVENANT:1:info:false | ELEVE_ADHERENT:5:success:false |
   PARENT_RESPONSABLE_LEGAL:1:danger:false
   ```

   `builtIn=true` pour les cinq, `immutable=true` uniquement pour `ADMINISTRATEUR`. Catalogue de la
   matrice : 17 permissions, dont les quatre nouvelles permissions protégées
   `identity/profile/{READ,CREATE,UPDATE,DELETE}` (`removable=false`), accordées par V20 au seul
   Profil Administrateur.

5. Realm Keycloak existant : au démarrage sur un volume déjà initialisé, le realm importé portait
   encore `supportedLocales = ['ar','fr']` (`defaultLocale = fr`). La mise à jour du realm via
   l'API Admin décrite dans [`runbook.md`](runbook.md) « Mise à jour d'un realm existant » a été
   appliquée (PUT du realm avec `supportedLocales = ['fr','ar','en']`, `defaultLocale = 'fr'`,
   `internationalizationEnabled = true`, thèmes `unify`) : réponse `204`, puis relecture
   `supportedLocales = ['ar','en','fr']`, `defaultLocale = 'fr'`. Le redémarrage de Keycloak
   recommandé par le runbook n'a pas été exécuté (consigne de validation sans `docker compose
   restart`) ; les fichiers anglais des thèmes étant déjà présents dans l'image reconstruite, la
   page de connexion est néanmoins passée en anglais immédiatement. En dehors de ce cas, suivre le
   runbook (redémarrage après mise à jour du realm).

## 1. Vérifications ciblées du contrat OpenAPI

Commande exécutée (script Node jetable avec le paquet `yaml`) :

```bash
node -e "const fs=require('fs'); const YAML=require('yaml'); \
  const doc=YAML.parseDocument(fs.readFileSync('docs/api/openapi.yaml','utf8')); \
  if(doc.errors.length) process.exit(1); console.log('YAML OK', doc.toJS().openapi);"
```

Résultats observés :

- **Parsing YAML OK** (`openapi: 3.1.0`), **32 chemins**, **43 opérations**, **234 `$ref`**, **0
  référence cassée**.
- Comparaison avec la spécification runtime `http://localhost:8080/v3/api-docs` : **43
  opérations**, **0 chemin ou `operationId` manquant ou en trop**. Les cinq opérations Profils
  correspondent : `GET /api/v1/profiles` → `listProfiles`, `POST /api/v1/profiles` →
  `createProfile`, `GET /api/v1/profiles/{code}` → `getProfile`, `PUT /api/v1/profiles/{code}` →
  `updateProfile`, `DELETE /api/v1/profiles/{code}` → `deleteProfile`.
- Schémas vérifiés : `ProfileResponse` (`code`, `nameFr`/`nameAr`/`nameEn`,
  `descriptionFr`/`descriptionAr`/`descriptionEn`, `color`, `mfaRequired`, `builtIn`, `immutable`,
  `accountCount`), `ProfileRequest`, `ProfileDetailsResponse`, `EffectivePermissionResponse` ;
  `MyProfileResponse` déclare `effectivePermissions` et `profileDetails` ; les Profils sont
  référencés par `ProfileCode` en chaîne (sans énumération fermée) dans `/me`, les comptes et la
  matrice ; `ApiError.code` inclut `PROFILE_NOT_FOUND`, `PROFILE_IMMUTABLE`, `PROFILE_UNDELETABLE`,
  `PROFILE_ASSIGNED` ; `FieldError.code` inclut `INVALID_COLOR`, `NAME_ALREADY_EXISTS` ;
  `AuditEventType` inclut `PROFILE_CREATED`, `PROFILE_UPDATED`, `PROFILE_DELETED` ; `language` des
  deux requêtes de changement d'e-mail vaut `fr`, `ar`, `en`.
- Aucun test backend/Web complet n'a été relancé dans ce ticket (vérification finale réservée à
  l'orchestrateur).

## 2. Création d'un Profil personnalisé trilingue (API) et validations

```bash
curl -sS -X POST http://localhost:8080/api/v1/profiles \
  -H "Authorization: Bearer $TOKEN_ADMIN" -H "Content-Type: application/json" \
  -d '{
    "nameFr":"Délégué validation",
    "nameAr":"مندوب التحقق",
    "nameEn":"Validation delegate",
    "descriptionFr":"Profil personnalisé de validation",
    "descriptionAr":"ملف شخصي مخصص للتحقق",
    "descriptionEn":"Custom validation profile",
    "color":"info",
    "mfaRequired":false
  }'
```

Résultat observé : `201` avec code généré `DELEGUE_VALIDATION`, `builtIn=false`,
`immutable=false`, `accountCount=0`, `mfaRequired=false`, `color=info`, et les six libellés
trilingues. Le Profil apparaît dans `GET /api/v1/profiles` après les cinq Profils intégrés, et dans
`GET /api/v1/permission-matrix` avec `permissions: []` et `effectivePermissions: []` (naissance sans
aucune permission).

Erreurs de validation observées avec le même endpoint :

| Cas | Statut | Corps observé |
| --- | --- | --- |
| `nameEn` absent | `400` | `VALIDATION_ERROR`, `details: [{field:"nameEn", code:"REQUIRED"}]` |
| `color: "rose"` | `400` | `VALIDATION_ERROR`, `details: [{field:"color", code:"INVALID_COLOR"}]` |
| `nameFr` de 81 caractères | `400` | `VALIDATION_ERROR`, `details: [{field:"nameFr", code:"TOO_LONG"}]` |
| `nameFr` déjà utilisé (`Délégué validation`) | `400` | `VALIDATION_ERROR`, `details: [{field:"nameFr", code:"NAME_ALREADY_EXISTS"}]` |

## 3. Attribution de permissions dans la matrice

Quatre attributions via `POST /api/v1/permission-matrix/profiles/DELEGUE_VALIDATION/permissions`
(`201` chacune) : `identity/profile/READ`, `identity/profile/CREATE`,
`identity/design-system/READ` et `identity/design-system/UPDATE`. Exemple :

```bash
curl -sS -X POST \
  http://localhost:8080/api/v1/permission-matrix/profiles/DELEGUE_VALIDATION/permissions \
  -H "Authorization: Bearer $TOKEN_ADMIN" -H "Content-Type: application/json" \
  -d '{"module":"identity","feature":"profile","action":"READ"}'
```

Observations :

- `GET /api/v1/permission-matrix/profiles/DELEGUE_VALIDATION/effective-permissions` renvoie `200`
  avec les quatre permissions (`identity/design-system/READ` et `UPDATE` avec `removable:true`,
  `identity/profile/READ` et `CREATE` avec `removable:false`).
- `DELETE .../permissions/identity/profile/READ` (permission protégée) renvoie `409
  PROTECTED_PERMISSION` (« Une permission nécessaire au module identité ne peut pas être
  retirée. ») : la permission n'est pas retirée.
- `GET /api/v1/permission-matrix/history?size=5` liste les quatre attributions avec
  `profile: "DELEGUE_VALIDATION"`, `grantedBefore=false`, `grantedAfter=true` ; le journal d'audit
  contient quatre `PERMISSION_MATRIX_UPDATED` (`details.permission`, `details.profile`,
  `details.change=GRANTED`).

## 4. Attribution du Profil à un Compte utilisateur

1. Création d'une **Personne** de validation (`201`, id `514600be-0c13-40ce-a614-0965b6ebd3a1`) :

   ```bash
   curl -sS -X POST http://localhost:8080/api/v1/persons \
     -H "Authorization: Bearer $TOKEN_ADMIN" -H "Content-Type: application/json" \
     -d '{"lastName":"Validation","firstName":"Profil","birthDate":"1990-05-12",
          "email":"profil.validation@example.test","phone":"+33 6 00 00 00 42"}'
   ```

2. Invitation du **Compte utilisateur** avec le Profil `INTERVENANT` : `201`, `status=ACTIVE`,
   `invitationStatus=PENDING`, `profiles=["INTERVENANT","ELEVE_ADHERENT"]`. Un e-mail d'action
   Keycloak arrive dans Mailpit pour `profil.validation@example.test` (objet français par défaut
   « Unify — Action requise sur votre compte »).

3. Attribution du **Profil personnalisé** :

   ```bash
   curl -sS -X POST \
     "http://localhost:8080/api/v1/persons/$PERSON_ID/account/profiles" \
     -H "Authorization: Bearer $TOKEN_ADMIN" -H "Content-Type: application/json" \
     -d '{"profile":"DELEGUE_VALIDATION"}'
   ```

   Résultat : `200`, `profiles=["INTERVENANT","ELEVE_ADHERENT","DELEGUE_VALIDATION"]`.
   `GET /api/v1/profiles` indique alors `accountCount=1` pour `DELEGUE_VALIDATION` (et les compteurs
   des Profils intégrés passent à 2 pour `INTERVENANT` et 6 pour `ELEVE_ADHERENT`). Le journal
   d'audit contient `ACCOUNT_PROFILES_CHANGED` (`profile=DELEGUE_VALIDATION`, `change=ASSIGNED`,
   `before=INTERVENANT,ELEVE_ADHERENT`, `after=INTERVENANT,ELEVE_ADHERENT,DELEGUE_VALIDATION`).

4. Attribution d'un code inconnu (`{"profile":"INCONNU_XYZ"}`) : `404 PROFILE_NOT_FOUND`
   (« Profil introuvable. »).

5. Pour la validation navigateur, le mot de passe local jetable du compte de test a été défini via
   l'API Admin Keycloak et `emailVerified` passé à `true` avec `requiredActions=[]` (aucun compte
   de démonstration modifié). Le premier appel authentifié à `/api/v1/me` a fait passer
   l'invitation de `PENDING` à `ACCEPTED`.

## 5. Navigation et actions Web selon les permissions effectives

Validation avec un navigateur Chromium headless jetable (Playwright, script hors dépôt) sur la SPA
réelle `http://localhost:5173` avec le compte de test (`profil.validation@example.test`).

| Contrôle | Résultat observé |
| --- | --- |
| Premier chargement anonyme | `lang="fr"`, `dir="ltr"`, `localStorage.unify.language` absent, sélecteur valorisé `fr` avec les options `Français`, `العربية`, `English` |
| Bascule en anglais | `lang="en"`, `dir="ltr"`, `localStorage.unify.language="en"`, `--font-family-base` = pile latine (`Geist Variable`, `Geist`, `Segoe UI`…), textes anglais (« Association management — secure space. ») |
| Connexion Keycloak | URL d'autorisation avec `ui_locales=en` ; page `lang="en"`, `dir="ltr"`, titre `Sign in to Unify`, textes `Association management`, `Email`, `Password`, `Forgot Password?`, `Sign In` |
| Tableau de bord | Titre et libellés anglais ; date `29/12/2026`, heure `20:32` ; sections intégrées `Instructor space` et `Student / Member space` ; carte générique personnalisée `Validation delegate` / `Custom validation profile` avec `data-profile-kind="custom"` et `data-profile-color="info"` |
| Navigation latérale | Uniquement `Dashboard`, `Profile`, `Profiles`, `Design system` ; absence de `People`, `Permissions matrix`, `Audit log` |
| Écran `/profils` | Table `Profiles list` avec les 5 Profils intégrés et `DELEGUE_VALIDATION` ; seul bouton d'action `Create profile` (permission `CREATE`) ; **0** bouton `Edit profile…` ni `Delete profile…` (pas de `UPDATE`/`DELETE`) |
| Écran `/administration/design-system` | Accessible avec `identity/design-system/READ` ; actions visibles avec `UPDATE` : `Set as default`, `Delete`, `Import theme`, `Import font` |
| Écran `/profil` | `Date of birth 12/05/1990` ; badges `Instructor`, `Student / Member`, `Validation delegate` issus de `profileDetails` ; panneau « Regional formats » : date `29/12/2026`, heure `20:32` (24 h), montant exemple `1 234,56 €` (EUR), fuseau `Europe/Paris` |
| État final | `lang="en"`, `dir="ltr"`, `unify.language="en"`, aucun libellé français de navigation (`Tableau de bord`, `Se connecter`, `Langue` absents) |

`GET /api/v1/me` avec le jeton du navigateur : `200`, `profiles=["INTERVENANT","ELEVE_ADHERENT",
"DELEGUE_VALIDATION"]`, `effectivePermissions` = les quatre permissions accordées,
`profileDetails` = `INTERVENANT` (`nameEn=Instructor`, `color=info`), `ELEVE_ADHERENT`
(`Student / Member`, `success`), `DELEGUE_VALIDATION` (`Validation delegate`, `info`).

Autorité du serveur vérifiée avec ce même jeton du Profil personnalisé :

| Appel | Statut observé |
| --- | --- |
| `GET /api/v1/profiles` | `200` |
| `GET /api/v1/persons` | `403 ACCESS_DENIED` |
| `GET /api/v1/permission-matrix` | `403 ACCESS_DENIED` |
| `GET /api/v1/audit-log` | `403 ACCESS_DENIED` |
| `DELETE /api/v1/profiles/INTERVENANT` | `403 ACCESS_DENIED` |
| `PUT /api/v1/profiles/DELEGUE_VALIDATION` | `403 ACCESS_DENIED` |

Les refus sont tracés dans le journal d'audit (`ACCESS_DENIED`, `reason=MISSING_PERMISSION`,
`permission=identity/profile/DELETE`, `identity/profile/UPDATE`,
`identity/permission-matrix/READ`, `identity/audit/READ`).

## 6. Refus de suppression et garde-fous

| Opération (avec `$TOKEN_ADMIN`) | Statut | Code / message observé |
| --- | --- | --- |
| `DELETE /api/v1/profiles/INTERVENANT` | `409` | `PROFILE_UNDELETABLE` — « Un Profil intégré ne peut pas être supprimé. » |
| `DELETE /api/v1/profiles/ADMINISTRATEUR` | `409` | `PROFILE_UNDELETABLE` |
| `PUT /api/v1/profiles/ADMINISTRATEUR` | `409` | `PROFILE_IMMUTABLE` — « Le Profil Administrateur est entièrement figé et ne peut pas être modifié. » |
| `DELETE /api/v1/profiles/DELEGUE_VALIDATION` (encore attribué au compte de test) | `409` | `PROFILE_ASSIGNED` — « Ce Profil est porté par 1 Compte(s) utilisateur et ne peut pas être supprimé. » |
| `DELETE /api/v1/profiles/INCONNU_XYZ` | `404` | `PROFILE_NOT_FOUND` |

Aucune de ces opérations refusées n'a écrit d'événement de mutation de Profil dans le journal
d'audit.

## 7. Bascule MFA d'un Profil (exigence TOTP et révocation)

Le Profil `DELEGUE_VALIDATION` avait été créé avec `mfaRequired=false` et était porté par le compte
de test actif. Avant la bascule, `GET /api/v1/me` avec le jeton du compte de test renvoyait `200`.

1. Passage de `mfaRequired` à `true` : `PUT /api/v1/profiles/DELEGUE_VALIDATION` avec les
   métadonnées complètes et `"mfaRequired":true` → `200` (`mfaRequired=true`), audit `PROFILE_UPDATED`
   (`details: {profile:"DELEGUE_VALIDATION", fields:"mfaRequired"}`).
2. Keycloak (API Admin) : l'utilisateur `profil.validation@example.test` porte l'action requise
   `requiredActions: ["CONFIGURE_TOTP"]` et sa liste de sessions `GET
   /admin/realms/unify/users/{id}/sessions` est vide (`[]`) : la session active a été révoquée au
   niveau Keycloak.
3. Nouvelle tentative de connexion (navigateur neuf, en anglais) : après saisie du mot de passe,
   Keycloak redirige vers
   `/realms/unify/login-actions/required-action?execution=CONFIGURE_TOTP...` avec le libellé
   anglais « Mobile Authenticator Setup » (« You need to set up Mobile Authenticator to activate
   your account… ») : le TOTP est immédiatement exigé.
4. Limite observée à consigner : le jeton d'accès JWT déjà émis avant la bascule reste accepté par
   l'API (`GET /api/v1/me` → `200`) jusqu'à son expiration (15 min) ; la bascule appelle la
   déconnexion Keycloak (`logout`) sans enregistrer d'entrée `session_revocations`, comportement
   identique à celui de l'attribution d'un Profil exigeant le MFA. La session Keycloak, elle, est
   bien révoquée et toute nouvelle connexion exige le TOTP.

## 8. Suppression d'un Profil non attribué et repli sur le code dans l'historique

1. Retrait du Profil du Compte utilisateur de test :

   ```bash
   curl -sS -X DELETE \
     "http://localhost:8080/api/v1/persons/$PERSON_ID/account/profiles/DELEGUE_VALIDATION" \
     -H "Authorization: Bearer $TOKEN_ADMIN"
   ```

   `200`, `profiles=["INTERVENANT","ELEVE_ADHERENT"]` ; audit `ACCOUNT_PROFILES_CHANGED`
   (`change=REMOVED`). `GET /api/v1/profiles/DELEGUE_VALIDATION` renvoie alors `accountCount=0`.

2. Suppression du Profil personnalisé non attribué : `DELETE
   /api/v1/profiles/DELEGUE_VALIDATION` → **`204`**. Vérifications :

   - `GET /api/v1/profiles/DELEGUE_VALIDATION` → `404 PROFILE_NOT_FOUND` ;
   - `GET /api/v1/profiles` ne liste plus que les cinq Profils intégrés ;
   - `GET /api/v1/permission-matrix` ne contient plus la colonne `DELEGUE_VALIDATION` (les lignes
     `profile_permissions` ont été supprimées en cascade) ;
   - `GET /api/v1/permission-matrix/history?size=10` renvoie toujours `200` et conserve les quatre
     modifications avec `profile: "DELEGUE_VALIDATION"` (code technique affiché à la place d'un
     libellé inexistant) ;
   - le journal d'audit contient `PROFILE_DELETED` (`details.profile=DELEGUE_VALIDATION`).

3. Repli dans l'interface : sur `/permissions` en session Administrateur (anglais), l'historique
   « Change history » affiche bien les quatre lignes `29/12/2026 20:27 Amina Demo
   DELEGUE_VALIDATION Identity — Design system themes — Update/Read` et `Identity — Profiles —
   Create/Read` : le code est utilisé à la place du libellé. L'écran `/profils` affiche les cinq
   Profils intégrés sans aucun bouton `Delete` (Administrateur en lecture seule, quatre autres
   éditables) et aucun Profil personnalisé résiduel.

## 9. Connexion Keycloak en anglais

- Avant mise à jour du realm, la page d'autorisation avec `ui_locales=en` restait en français
  (`lang="fr"`, titre « Se connecter à Unify », options `Arabe (العربية)` / `Français`) car le
  realm existant ne déclarait que `['ar','fr']`.
- Après la mise à jour du realm via l'API Admin (§0.5), avec `ui_locales=en` :

  ```text
  <html class="login-pf" lang="en" dir="ltr">
  <title>Sign in to Unify</title>
  Textes : Unify · Association management · Sign in to Unify · Arabic (العربية) · English ·
           French (Français) · Email · Password · Forgot Password? · Sign In
  ```

- Le Web transmet bien `ui_locales=en` à l'URL d'autorisation OIDC lorsque la langue active est
  l'anglais (`...&ui_locales=en`), comme observé lors de la connexion du compte de test.
- La page de configuration TOTP consécutive à la bascule MFA (§7) est également rendue en anglais
  (`lang="en"`, « Mobile Authenticator Setup »).

## 10. E-mails de changement d'e-mail en anglais (Mailpit)

Avec le jeton du compte de test `profil.validation@example.test` :

1. Langue invalide (`language:"es"`) :

   ```bash
   curl -sS -X PUT http://localhost:8080/api/v1/me/email \
     -H "Authorization: Bearer $TOKEN_UTILISATEUR" -H "Content-Type: application/json" \
     -d '{"email":"nouvelle.adresse.en@example.test","language":"es"}'
   ```

   `400 VALIDATION_ERROR`, `details: [{field:"language", code:"INVALID_LANGUAGE"}]`.

2. Demande en anglais (`language:"en"`) : `202` avec
   `{"pendingEmail":"nouvelle.adresse.en@example.test","pendingEmailExpiresAt":"2026-12-30T19:32:39.491214Z"}`.
   `GET /api/v1/me` expose `pendingEmail` pendant l'attente.

3. Après traitement par le worker, Mailpit (`GET http://localhost:8025/api/v1/messages`) contient
   les deux nouveaux messages attendus, en anglais :

   | Destinataire | Objet | Langue HTML | Contenu observé |
   | --- | --- | --- | --- |
   | `nouvelle.adresse.en@example.test` | `Verify your new email address` | `lang="en" dir="ltr"` | « Hello, You asked to use this address as the new email address for your Unify account… » + lien `http://localhost:5173/confirmer-email?token=…` (jeton 43 caractères) |
   | `profil.validation@example.test` | `Email address change request` | `lang="en" dir="ltr"` | « Hello, A request to change the email address of your Unify account has been recorded… » sans lien |

   Aucun texte français résiduel dans les sujets ou corps (le chemin de lien
   `/confirmer-email` est la seule chaîne contenant « confirmer »).

4. Annulation de la demande en attente : `DELETE /api/v1/me/email` → `204`, puis `GET /api/v1/me`
   renvoie `pendingEmail: null` ; audit `PERSON_EMAIL_CHANGE_CANCELLED` (`channel=SELF_SERVICE`).

L'e-mail d'invitation Keycloak antérieur envoyé à `profil.validation@example.test` était en
français (langue par défaut du realm, compte sans attribut `locale`), ce qui est attendu ; il ne
s'agit pas d'un e-mail de changement d'e-mail.

## 11. Formats régionaux français en anglais

Observations dans la SPA en mode anglais (`lang="en"`, `dir="ltr"`) :

- tableau de bord : « Today’s date » = `29/12/2026`, « Paris time » = `20:32` (24 h) ;
- page « My profile » : date de naissance `12/05/1990` ; panneau « Regional formats : Regional
  formats remain French regardless of the selected language » avec date `29/12/2026`, heure
  `20:32 (24 h)`, montant `1 234,56 €` (EUR), fuseau `Europe/Paris`.

Les formats JJ/MM/AAAA, heure 24 h, séparateurs français, devise EUR et fuseau Europe/Paris sont
donc conservés à l'identique en français, en arabe et en anglais.

## 12. Journal d'audit et état final

Entrées d'audit observées pour la validation (en plus des entrées antérieures) :

- `PROFILE_CREATED` (profile `DELEGUE_VALIDATION`) ;
- quatre `PERMISSION_MATRIX_UPDATED` (`profile=DELEGUE_VALIDATION`, `change=GRANTED`) ;
- `ACCOUNT_PROFILES_CHANGED` (`ASSIGNED`) ;
- `PERSON_EMAIL_CHANGE_REQUESTED` puis `PERSON_EMAIL_CHANGE_CANCELLED` (`SELF_SERVICE`) ;
- `PROFILE_UPDATED` (`fields=mfaRequired`) lors de la bascule MFA (§7) ;
- plusieurs `ACCESS_DENIED` (`MISSING_PERMISSION` pour `identity/profile/DELETE`,
  `identity/profile/UPDATE`, `identity/permission-matrix/READ`, `identity/audit/READ`) ;
- `ACCOUNT_PROFILES_CHANGED` (`REMOVED`) puis `PROFILE_DELETED`
  (`profile=DELEGUE_VALIDATION`) lors du retrait et de la suppression (§8).

Ordre de séquence observé pour les événements de mutation : `PROFILE_CREATED` (139),
`PERMISSION_MATRIX_UPDATED` (140–143), `ACCOUNT_PROFILES_CHANGED` `ASSIGNED` (146),
`PROFILE_UPDATED` (156), `ACCOUNT_PROFILES_CHANGED` `REMOVED` (157), `PROFILE_DELETED` (158).

État laissé dans la pile (arrêtée ensuite par l'orchestrateur, aucune commande `docker compose`
d'arrêt lancée ici) :

- Profil personnalisé `DELEGUE_VALIDATION` supprimé ; catalogue ramené aux cinq Profils intégrés ;
- compte de validation `profil.validation@example.test` conservé avec les Profils
  `INTERVENANT` et `ELEVE_ADHERENT`, action requise Keycloak `CONFIGURE_TOTP`, aucune demande de
  changement d'e-mail en attente ;
- realm Keycloak mis à jour avec `supportedLocales = ['ar','en','fr']` et `defaultLocale = 'fr'` ;
- Mailpit contient trois messages : l'e-mail d'action Keycloak français antérieur et les deux
  e-mails anglais de changement d'e-mail (vérification et notification).

## 13. Limites et points de vigilance

- La vérification finale complète (`./mvnw -B verify`, `npm ci && npm test && npm run typecheck &&
  npm run lint && npm run build`) n'a pas été exécutée dans ce ticket documentaire ; seuls les
  contrôles ciblés ci-dessus (YAML/OpenAPI, scripts Playwright et appels HTTP réels) l'ont été.
- La prise en charge de l'anglais par Keycloak sur un environnement **existant** exige la mise à
  jour du realm par l'API Admin décrite dans le `runbook` (`--import-realm` n'importe le realm
  qu'à sa création). Sur un environnement neuf, le realm versionné contient déjà `en`.
- Le jeton d'accès stateless déjà émis avant la bascule `mfaRequired` d'un Profil reste accepté
  jusqu'à son expiration (15 min) ; la session Keycloak est révoquée et la connexion suivante est
  immédiatement soumise au TOTP (`CONFIGURE_TOTP`). C'est le comportement actuel, commun à
  l'attribution d'un Profil exigeant le MFA.
- Les noms et descriptions de Profils sont des contenus saisis par l'administration : en anglais,
  l'écran `/profils` affiche les trois noms saisis (français, arabe, anglais) et l'utilisateur
  connecté voit le nom de la langue active. Les thèmes et polices du design system restent des
  contenus mono-langue.
