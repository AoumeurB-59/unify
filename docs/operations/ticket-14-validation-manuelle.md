# Validation manuelle — ticket 14 (espace authentifié Web, profil, langue FR/AR RTL, thème, tableau de bord)

Mode opératoire pour vérifier le socle de l'espace Web authentifié (ADR 0022, ADR 0034) : connexion
via Keycloak en Authorization Code + PKCE, déconnexion et gestion de l'expiration de session, page
profil (identité, e-mail, Profils attribués), choix de la langue français/arabe avec RTL complet
(direction, polices, mise en page) et préférence conservée, bascule thème clair/sombre (défaut
suivant le système), tableau de bord adapté aux Profils et formats régionaux français quelle que
soit la langue (date JJ/MM/AAAA, heure 24 h, devise EUR, fuseau Europe/Paris). Toutes les commandes
sont à lancer depuis **Git Bash** à la racine du dépôt (`unify`).

## 0. Prérequis

1. Docker Desktop démarré (`docker info --format '{{.ServerVersion}}'`).
2. Node.js 24 et dépendances Web installées (`cd web && npm ci`).
3. Environnement local : `cp .env.example .env` (valeurs de développement uniquement).
4. Un Compte utilisateur activable : soit un compte fictif du jeu de démonstration
   (`admin.demo@example.test` en développement, voir `docs/operations/ticket-19-validation-manuelle.md`),
   soit le premier Administrateur amorcé (voir `docs/operations/ticket-06-validation-manuelle.md`).
   Dans les deux cas, l'activation se fait via le lien reçu dans Mailpit (mot de passe, puis MFA
   TOTP si le Profil est à privilèges).

## 1. Vérifications automatisées

```bash
cd web
npm ci
npm run typecheck
npm run lint
npm run format:check
npm test
npm run build
npm run test:e2e
```

Attendu — en plus des tests des tickets précédents :

- `App.test.tsx` : écran anonyme (bouton « Se connecter »), état de chargement, erreur de
  connexion, déconnexion ;
- `AuthenticatedSpace.test.tsx` : chargement du profil, écrans selon le Profil, refus sur les
  écrans réservés à l'Administrateur, session expirée ;
- `ProfilePage.test.tsx` : identité, e-mail, Profils attribués, formats régionaux, historique de
  connexions ;
- `DashboardPage.test.tsx` : espace adapté aux Profils (une carte par Profil attribué, message
  lorsqu'aucun espace n'est attribué), date du jour et heure de Paris ;
- `translations.test.ts` : clés françaises et arabes complètes ;
- `formatters.test.ts` : date `JJ/MM/AAAA`, heure 24 h, devise `EUR`, fuseau `Europe/Paris`
  indépendants de la langue ;
- `theme.test.tsx` : thème suivant le système par défaut, bascule clair/sombre, préférence
  conservée dans `localStorage` (`unify.theme`) ;
- `authClient.test.ts` et `oidcConfig.test.ts` : autorisation OIDC `code` + PKCE S256, portée
  `openid profile email`, redirection et fin de session ;
- `npm run test:e2e` (4 tests sur le build de prévisualisation, sans Docker) : fumée, écran de
  connexion redirigeant vers l'autorisation OIDC simulée, espace authentifié mocké (tableau de bord
  puis profil), bascule arabe RTL. Le parcours complet sur pile réelle est exécuté à la demande
  (voir `docs/operations/ticket-20-validation-manuelle.md`).

## 2. Démarrer la pile et se connecter

```bash
docker compose up -d --build
docker compose ps
```

Attendre que `postgres`, `keycloak`, `mailpit`, `backend`, `worker` et `web` soient `healthy`, puis
ouvrir http://localhost:5173.

1. La page anonyme affiche la mention « Gestion associative — espace sécurisé. » et le bouton
   « Se connecter ».
2. Cliquer sur « Se connecter » : redirection vers Keycloak (`/realms/unify/protocol/openid-connect/auth`,
   thème Unify en français), saisie de l'e-mail et du mot de passe du compte activé, puis retour
   sur `http://localhost:5173/auth/callback`.
3. L'utilisateur arrive sur son tableau de bord.

## 3. Tableau de bord adapté aux Profils

- Le titre « Tableau de bord » et « Bonjour {prénom} » s'affichent avec le nom de l'utilisateur.
- Les Profils attribués sont affichés en badges (« Administrateur », « Élève / Adhérent »,
  « Intervenant », « Parent / Responsable légal », « Personnel administratif »).
- La section « Vos espaces » présente une carte par Profil attribué :
  - `ADMINISTRATEUR` → « Administration » ;
  - `PERSONNEL_ADMINISTRATIF` → « Suivi administratif » ;
  - `INTERVENANT` → « Espace Intervenant » ;
  - `ELEVE_ADHERENT` → « Espace Élève / Adhérent » ;
  - `PARENT_RESPONSABLE_LEGAL` → « Espace Parent / Responsable légal ».
- Un Compte utilisateur sans autre Profil que `ELEVE_ADHERENT` ne voit que la carte « Espace Élève /
  Adhérent » ; un compte sans Profil afficherait « Aucun espace n’est attribué à votre Compte
  utilisateur. ».
- La navigation de l'en-tête suit les Profils : « Tableau de bord » et « Profil » pour tous,
  « Personnes », « Permissions » et « Journal d’audit » pour l'Administrateur uniquement.

## 4. Page profil

Cliquer sur « Profil » dans l'en-tête (route `/profil`) :

- section « Identité » : nom, prénom, date de naissance au format `JJ/MM/AAAA`, e-mail ;
- section « Profils attribués » : les Profils du Compte utilisateur ;
- section « Formats régionaux » : date du jour `JJ/MM/AAAA`, heure courante 24 h, exemple de montant
  en euros, fuseau `Europe/Paris`, avec la mention « Les formats régionaux restent français quelle
  que soit la langue choisie. » ;
- section « Historique de mes connexions » (voir
  `docs/operations/ticket-18-validation-manuelle.md`).

## 5. Langue français / arabe et RTL

Dans l'en-tête, liste « Langue » (identifiant `#language-select`) :

1. Choisir « العربية ». Attendu : `<html lang="ar" dir="rtl">`, tous les libellés basculent en
   arabe (titre « لوحة التحكم », salutation « مرحبًا {prénom} », navigation…), la police Noto Sans
   Arabic est appliquée et la mise en page est inversée de droite à gauche.
2. Les **formats régionaux restent français** en arabe (date `JJ/MM/AAAA`, heure 24 h, EUR,
   `Europe/Paris`, noms des mois/jours français).
3. Recharger la page : la langue arabe est conservée (`localStorage` : `unify.language = ar`).
4. Revenir à « Français » : `dir="ltr"`, `lang="fr"`, libellés français restaurés.

## 6. Thème clair / sombre

- Par défaut la préférence est « système » : le thème suit `prefers-color-scheme` du système
  (`data-theme` sur `<html>` vaut `light` ou `dark`).
- Le bouton de l'en-tête indique l'action : « Passer au thème sombre » en clair, « Passer au thème
  clair » en sombre. Le clic bascule le thème, conservé dans `localStorage` (`unify.theme`).
- Quand une préférence explicite est choisie, le bouton « Suivre le système » apparaît et permet de
  revenir au comportement par défaut.
- Recharger la page : la préférence de thème est conservée.

## 7. Déconnexion et expiration de session

1. Cliquer sur « Se déconnecter » : la session Keycloak est fermée (fin de session OIDC), retour
   sur l'écran anonyme ; un simple retour arrière ne réaffiche pas l'espace authentifié.
2. Expiration : laisser expirer la session ou arrêter Keycloak (`docker compose stop keycloak`) puis
   recharger l'application avec un jeton expiré : le renouvellement silencieux échoue et l'écran
   affiche « Votre session a expiré. Veuillez vous reconnecter. » avec le bouton « Se connecter »
   (`docker compose start keycloak` pour reprendre).
3. Un jeton encore techniquement valide mais lié à un Compte utilisateur désactivé est refusé par
   l'API : le Web affiche « Accès refusé » / compte inactif (voir
   `docs/operations/ticket-10-validation-manuelle.md`).

## 8. Accessibilité de base

- Lien d'évitement « Aller au contenu principal » en premier focus clavier (`Tab`), cible `#contenu`.
- Navigation complète au clavier : en-tête, changement de langue, thème, déconnexion, navigation
  principale avec `aria-current="page"` sur l'entrée active.
- Libellés associés aux champs (`Langue`), contrastes des palettes claire et sombre.
