# Documentation du domaine

Comment les skills d'ingénierie doivent consommer la documentation métier de ce dépôt pendant l'exploration du code.

## Avant d'explorer, lire

- **`GLOSSARY.md`** à la racine du dépôt, ou
- **`GLOSSARY-MAP.md`** à la racine s'il existe : il pointe vers un `GLOSSARY.md` par contexte. Lire chaque glossaire pertinent pour le sujet.
- **`docs/adr/`** : lire les ADR qui touchent la zone à modifier. En contexte multiple, vérifier aussi `src/<context>/docs/adr/` pour les décisions propres au contexte.

Si l'un de ces fichiers n'existe pas, **continuer sans rien signaler**. Ne pas signaler son absence et ne pas proposer de le créer d'emblée. Le skill `/domain-modeling` (accessible via `/grill-with-docs` et `/improve-codebase-architecture`) les crée au fil de l'eau quand des termes ou décisions sont réellement tranchés.

## Structure des fichiers

Dépôt mono-contexte (cas le plus courant) :

```
/
├── GLOSSARY.md
├── docs/adr/
│   ├── 0001-event-sourced-orders.md
│   └── 0002-postgres-for-write-model.md
└── src/
```

Dépôt multi-contextes (présence d'un `GLOSSARY-MAP.md` à la racine) :

```
/
├── GLOSSARY-MAP.md
├── docs/adr/                          ← décisions à l'échelle du système
└── src/
    ├── ordering/
    │   ├── GLOSSARY.md
    │   └── docs/adr/                  ← décisions propres au contexte
    └── billing/
        ├── GLOSSARY.md
        └── docs/adr/
```

## Utiliser le vocabulaire du glossaire

Quand un livrable nomme un concept métier (titre d'issue, proposition de refactoring, hypothèse, nom de test), utiliser le terme tel que défini dans `GLOSSARY.md`. Ne pas dériver vers des synonymes que le glossaire évite explicitement.

Si le concept nécessaire n'existe pas encore dans le glossaire, c'est un signal : soit on invente un langage que le projet n'utilise pas (reconsidérer), soit il y a un vrai manque (le noter pour `/domain-modeling`).

## Signaler les conflits avec les ADR

Si un livrable contredit une ADR existante, le signaler explicitement plutôt que de la surcharger silencieusement :

> _Contredit l'ADR-0007 (event-sourced orders), mais mérite d'être rouvert car…_
