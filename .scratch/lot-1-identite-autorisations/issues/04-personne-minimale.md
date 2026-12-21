# 04: Personne minimale : créer, consulter, rechercher

**What to build:** L'entité **Personne** minimale du lot 1 (ADR 0022) : identité civile (nom, prénom, date de naissance) et coordonnées (e-mail, téléphone), sans aucune qualité stockée et existant indépendamment d'un Compte utilisateur. L'Administrateur peut créer une Personne, consulter la liste paginée, la fiche détaillée et rechercher par nom, prénom ou e-mail, via l'API REST versionnée documentée par OpenAPI.

**Blocked by:** 03: Authentification Keycloak : realm, thème FR/AR/RTL, MFA, mots de passe, e-mails, SPA OIDC

**Status:** done

- [x] Le domaine `Personne` porte nom, prénom, date de naissance, e-mail et téléphone sans aucune qualité stockée ; il valide les champs obligatoires, normalise l'e-mail et refuse un e-mail en double.
- [x] La migration Flyway crée le schéma Personne ; les entités JPA et le mapping vivent dans l'adaptateur de persistance, jamais dans `domain`.
- [x] `POST /api/v1/persons` crée une Personne ; `GET /api/v1/persons` liste avec pagination ; `GET /api/v1/persons/{id}` retourne la fiche détaillée ; la recherche filtre par nom, prénom ou e-mail.
- [x] Les erreurs exposent des codes stables (validation, doublon, introuvable), les messages étant localisés côté client ; la spécification OpenAPI est à jour.
- [x] Un appel sans jeton valide est refusé (401) ; à ce stade tout utilisateur authentifié peut appeler les endpoints, le contrôle par permission étant branché au ticket 05.
- [x] Les tests unitaires du domaine s'exécutent sans Spring ni base ; les tests d'intégration Testcontainers couvrent la migration, la persistance et l'API (201, 200, 400, 404, 409, pagination, recherche).
