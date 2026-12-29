# Anglais comme troisième langue du produit

Complète la règle des langues du produit (français et arabe au lot 1, ADR 0034 et
`PRODUCT_DEFINITION.md` §17). S'appuie sur l'[ADR 0043](0043-profils-administrables-en-base.md)
(libellés trilingues des Profils).

## Contexte

Au lot 1, l'application est bilingue français / arabe avec prise en charge RTL pour l'arabe : le
Web porte deux dictionnaires complets (`fr`, `ar`) avec test de parité, le thème Keycloak et ses
messages personnalisés existent en `fr`/`ar`, le realm ne déclare que `fr` et `ar` comme langues
supportées, et le worker envoie les e-mails techniques de changement d'e-mail en `fr`/`ar`
(`EmailChangeLanguage`, contrainte SQL `language IN ('fr', 'ar')`). Les paramètres régionaux sont
fixés sur français/France quelle que soit la langue (§17.2). L'Administration veut ajouter
l'**anglais** comme troisième langue utilisable.

## Décision

1. **Anglais sur toutes les surfaces utilisateur.** `en` devient une troisième langue complète
   des libellés et messages destinés aux utilisateurs : **Web** (toutes les chaînes, y compris
   écrans d'administration, dialogues, accessibilité et messages d'erreur, avec parité complète
   des clés vérifiée par test), **thème Keycloak** (messages personnalisés `messages_en.properties`
   du thème de connexion et du thème d'e-mail, modèles qui continuent d'utiliser les clés
   localisées), **realm Keycloak** (`supportedLocales` = `fr`, `ar`, `en`, `defaultLocale` toujours
   `fr`), **e-mails techniques du worker** (vérification et notification de changement d'e-mail :
   sujets et modèles HTML anglais), **demandes de changement d'e-mail** (la langue acceptée passe
   à `fr`, `ar` ou `en` dans l'API, l'enum `EmailChangeLanguage` de l'identité et du worker, la
   contrainte SQL `language IN ('fr', 'ar', 'en')` via une nouvelle migration, et le contrat
   OpenAPI) et **libellés des Profils** (noms obligatoires et descriptions facultatives dans les
   trois langues, ADR 0043). Les champs techniques `message` des erreurs API et le contrat
   OpenAPI restent en français : l'interface n'affiche jamais ces messages bruts et mappe les
   codes d'erreur vers ses traductions. Les noms de thèmes et de polices du design system restent
   des contenus mono-langue tels qu'importés.

2. **Préférence de langue inchangée.** La langue choisie reste stockée dans le navigateur
   (`localStorage`), transmise à Keycloak au moment de la connexion (`ui_locales`) et jointe aux
   demandes de changement d'e-mail depuis la langue active de l'interface ; aucune préférence de
   langue n'est persistée côté serveur ni dans le Compte utilisateur. La langue par défaut reste le
   **français**, quelle que soit la langue du navigateur ; l'utilisateur choisit manuellement
   parmi Français, العربية et English dans le sélecteur. Le sélecteur et la lecture de la
   préférence acceptent les trois codes.

3. **Direction et polices.** Seul l'arabe est RTL ; le français et l'anglais sont LTR. La langue
   active détermine `lang` et `dir` sur le document, le choix de la pile typographique du design
   system (pile latine pour `fr` et `en`, pile arabe pour `ar`) et la direction des composants
   (toasts, etc.). Les variantes de thème et l'accessibilité restent inchangées.

4. **Paramètres régionaux inchangés.** La règle du §17.2 de `PRODUCT_DEFINITION.md` s'applique à
   l'anglais : dates `JJ/MM/AAAA`, heure sur 24 heures, séparateurs de nombres français, devise
   EUR, fuseau Europe/Paris, calendrier grégorien. L'anglais ne traduit que les textes, sans
   introduire de formats anglais.

5. **Repli pour les descriptions.** Les noms de Profils étant obligatoires dans les trois langues,
   il n'y a pas de repli de nom ; pour une description absente dans la langue active, l'affichage
   utilise la description française si elle est renseignée, sinon une phrase générique localisée
   dans la langue active (ADR 0043).

## Options considérées et écartées

- **Anglais limité au Web** : écarté — la connexion, le MFA, les e-mails d'activation et les
  e-mails techniques de changement d'e-mail resteraient en français ou en arabe, ce qui donne une
  expérience incohérente pour un utilisateur anglophone.
- **Appliquer des formats régionaux anglais à la langue anglaise** : écarté — le produit a fixé
  les paramètres régionaux sur français/France indépendamment de la langue (§17.2) ; les changer
  pour l'anglais imposerait de revoir tous les formateurs et leurs tests.
- **Détecter la langue du navigateur ou persister la préférence côté serveur** : écarté pour
  cette évolution — le mécanisme existant (stockage navigateur, `ui_locales`, langue de la
  demande d'e-mail) suffit et reste identique pour les trois langues ; la détection ou la
  persistance serveur est un chantier distinct.
- **Rendre les langues administrables dynamiquement en base** : écarté — la demande porte sur une
  troisième langue identifiée, l'anglais ; les dictionnaires restent dans le code pour le Web et
  les thèmes, seule la volumétrie des libellés de Profils passe en base (ADR 0043).
- **Laisser le choix de la langue par défaut à l'anglais** : écarté — le français reste la langue
  de référence du produit et la valeur par défaut de l'application et du realm.

## Conséquences

- Toutes les surfaces utilisateur sont disponibles en français, arabe (RTL) et anglais (LTR) ;
  les tests de parité des traductions Web couvrent les trois dictionnaires.
- Le realm Keycloak déclare `en` et les thèmes personnalisés fournissent leurs libellés anglais ;
  les e-mails techniques du worker disposent de modèles anglais et la contrainte SQL sur la langue
  des demandes de changement d'e-mail est étendue par une nouvelle migration.
- Les paramètres régionaux restent français/France pour les trois langues.
- Les libellés des Profils (intégrés et personnalisés) sont trilingues et l'interface choisit le
  libellé de la langue active.
