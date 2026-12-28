/* Fichier généré par dashboard/generate.mjs — ne pas modifier à la main. */
window.UNIFY_DASHBOARD_DATA = {
  "generatedAt": "2026-12-28T21:59:10.531Z",
  "project": {
    "name": "Unify",
    "lot": "Lot 1 — Identité, authentifications et autorisations",
    "lotSpec": "docs/specs/lot-1-identite-autorisations.md"
  },
  "progress": {
    "lots": [
      "lot-1"
    ],
    "features": [
      {
        "slug": "identite-autorisations",
        "lot": "lot-1",
        "name": "Identité & autorisations",
        "tickets": 32,
        "done": 32,
        "percent": 100
      },
      {
        "slug": "modification-identite-email",
        "lot": "lot-1",
        "name": "Modification de l’identité e-mail",
        "tickets": 5,
        "done": 5,
        "percent": 100
      },
      {
        "slug": "modification-personne",
        "lot": "lot-1",
        "name": "Modification de la Personne",
        "tickets": 2,
        "done": 2,
        "percent": 100
      },
      {
        "slug": "polices-design-system",
        "lot": "lot-1",
        "name": "Polices du design system",
        "tickets": 4,
        "done": 4,
        "percent": 100
      },
      {
        "slug": "socle-technique-java-25",
        "lot": "lot-1",
        "name": "Socle technique Java 25",
        "tickets": 3,
        "done": 3,
        "percent": 100
      },
      {
        "slug": "themes-design-system",
        "lot": "lot-1",
        "name": "Thèmes du design system",
        "tickets": 4,
        "done": 4,
        "percent": 100
      },
      {
        "slug": "web-design-system",
        "lot": "lot-1",
        "name": "Design system Web",
        "tickets": 7,
        "done": 7,
        "percent": 100
      }
    ],
    "totalFeatures": 7,
    "doneFeatures": 7,
    "totalTickets": 57,
    "doneTickets": 57,
    "percent": 100
  },
  "calibration": {
    "tickets": 22,
    "features": [
      {
        "feature": "modification-identite-email",
        "name": "Modification de l’identité e-mail",
        "tickets": 5,
        "agentMin": 1157.3,
        "integrationMin": 277,
        "filesChanged": 244,
        "insertions": 14496,
        "deletions": 478,
        "testFilesChanged": 89,
        "contention": 3
      },
      {
        "feature": "web-design-system",
        "name": "Design system Web",
        "tickets": 7,
        "agentMin": 756.6999999999999,
        "integrationMin": 114,
        "filesChanged": 120,
        "insertions": 9552,
        "deletions": 1274,
        "testFilesChanged": 27,
        "contention": 6
      },
      {
        "feature": "themes-design-system",
        "name": "Thèmes du design system",
        "tickets": 4,
        "agentMin": 269.7,
        "integrationMin": 121,
        "filesChanged": 122,
        "insertions": 10171,
        "deletions": 281,
        "testFilesChanged": 21,
        "contention": 2
      },
      {
        "feature": "modification-personne",
        "name": "Modification de la Personne",
        "tickets": 2,
        "agentMin": 244.2,
        "integrationMin": 673,
        "filesChanged": 88,
        "insertions": 5179,
        "deletions": 368,
        "testFilesChanged": 27,
        "contention": 1
      },
      {
        "feature": "polices-design-system",
        "name": "Polices du design system",
        "tickets": 4,
        "agentMin": 208.8,
        "integrationMin": 167.5,
        "filesChanged": 110,
        "insertions": 7809,
        "deletions": 370,
        "testFilesChanged": 33,
        "contention": 4
      }
    ],
    "totalAgentMin": 2636.7,
    "totalIntegrationMin": 1352.5,
    "totalFilesChanged": 684,
    "totalInsertions": 47207,
    "totalDeletions": 2771,
    "testFilesChanged": 197,
    "contentionCount": 16,
    "flakyCount": 0,
    "parallelTickets": 6,
    "estimatedTickets": 17,
    "estimatedInRange": 5,
    "estimated": [
      {
        "feature": "web-design-system",
        "featureName": "Design system Web",
        "ticket": "05",
        "title": "Écrans d'administration : matrice des permissions et journal d'audit",
        "estimatedMin": 90,
        "estimatedMax": 125,
        "actualAgentMin": 87.9,
        "status": "surestimé",
        "offByMin": -2.0999999999999943
      },
      {
        "feature": "web-design-system",
        "featureName": "Design system Web",
        "ticket": "07",
        "title": "Documentation, ADR et vérification finale",
        "estimatedMin": 45,
        "estimatedMax": 75,
        "actualAgentMin": 55.5,
        "status": "dans la fourchette",
        "offByMin": 0
      },
      {
        "feature": "modification-personne",
        "featureName": "Modification de la Personne",
        "ticket": "01",
        "title": "Édition self-service de mon profil (nom, prénom, téléphone) avec audit et garde d'anonymisation",
        "estimatedMin": 110,
        "estimatedMax": 155,
        "actualAgentMin": 164,
        "status": "sous-estimé",
        "offByMin": 9
      },
      {
        "feature": "modification-personne",
        "featureName": "Modification de la Personne",
        "ticket": "02",
        "title": "Édition d'une Personne par l'Administrateur depuis sa fiche (permission person/person/UPDATE)",
        "estimatedMin": 95,
        "estimatedMax": 130,
        "actualAgentMin": 80.2,
        "status": "surestimé",
        "offByMin": -14.799999999999997
      },
      {
        "feature": "modification-identite-email",
        "featureName": "Modification de l’identité e-mail",
        "ticket": "01",
        "title": "Date de naissance éditable en self-service et en administration",
        "estimatedMin": 80,
        "estimatedMax": 115,
        "actualAgentMin": 105.7,
        "status": "dans la fourchette",
        "offByMin": 0
      },
      {
        "feature": "modification-identite-email",
        "featureName": "Modification de l’identité e-mail",
        "ticket": "02",
        "title": "Demande de changement d'e-mail self-service et envoi de la vérification par le worker",
        "estimatedMin": 130,
        "estimatedMax": 190,
        "actualAgentMin": 140.9,
        "status": "dans la fourchette",
        "offByMin": 0
      },
      {
        "feature": "modification-identite-email",
        "featureName": "Modification de l’identité e-mail",
        "ticket": "03",
        "title": "Confirmation publique et bascule de l'identité de connexion",
        "estimatedMin": 120,
        "estimatedMax": 170,
        "actualAgentMin": 154.5,
        "status": "dans la fourchette",
        "offByMin": 0
      },
      {
        "feature": "modification-identite-email",
        "featureName": "Modification de l’identité e-mail",
        "ticket": "04",
        "title": "Changement d'e-mail par l'Administrateur (avec et sans Compte utilisateur)",
        "estimatedMin": 85,
        "estimatedMax": 125,
        "actualAgentMin": 693.4,
        "status": "sous-estimé",
        "offByMin": 568.4
      },
      {
        "feature": "modification-identite-email",
        "featureName": "Modification de l’identité e-mail",
        "ticket": "05",
        "title": "Parcours E2E sur pile réelle du changement d'e-mail vérifié",
        "estimatedMin": 65,
        "estimatedMax": 95,
        "actualAgentMin": 62.8,
        "status": "surestimé",
        "offByMin": -2.200000000000003
      },
      {
        "feature": "themes-design-system",
        "featureName": "Thèmes du design system",
        "ticket": "01",
        "title": "Catalogue public et sélection du thème",
        "estimatedMin": 105,
        "estimatedMax": 145,
        "actualAgentMin": 59.3,
        "status": "surestimé",
        "offByMin": -45.7
      },
      {
        "feature": "themes-design-system",
        "featureName": "Thèmes du design system",
        "ticket": "02",
        "title": "Import d un thème par l Administrateur",
        "estimatedMin": 90,
        "estimatedMax": 130,
        "actualAgentMin": 97.1,
        "status": "dans la fourchette",
        "offByMin": 0
      },
      {
        "feature": "themes-design-system",
        "featureName": "Thèmes du design system",
        "ticket": "03",
        "title": "Suppression et thème par défaut administrés",
        "estimatedMin": 55,
        "estimatedMax": 85,
        "actualAgentMin": 87.1,
        "status": "sous-estimé",
        "offByMin": 2.0999999999999943
      },
      {
        "feature": "themes-design-system",
        "featureName": "Thèmes du design system",
        "ticket": "04",
        "title": "Documentation et validation manuelle",
        "estimatedMin": 55,
        "estimatedMax": 85,
        "actualAgentMin": 26.2,
        "status": "surestimé",
        "offByMin": -28.8
      },
      {
        "feature": "polices-design-system",
        "featureName": "Polices du design system",
        "ticket": "01",
        "title": "Socle des polices : stockage, import API, catalogue public et rendu dynamique Web",
        "estimatedMin": 115,
        "estimatedMax": 155,
        "actualAgentMin": 69.9,
        "status": "surestimé",
        "offByMin": -45.099999999999994
      },
      {
        "feature": "polices-design-system",
        "featureName": "Polices du design system",
        "ticket": "02",
        "title": "Administration des polices et suppression protégée",
        "estimatedMin": 85,
        "estimatedMax": 125,
        "actualAgentMin": 53.2,
        "status": "surestimé",
        "offByMin": -31.799999999999997
      },
      {
        "feature": "polices-design-system",
        "featureName": "Polices du design system",
        "ticket": "03",
        "title": "Suppression élargie des thèmes",
        "estimatedMin": 45,
        "estimatedMax": 75,
        "actualAgentMin": 43,
        "status": "surestimé",
        "offByMin": -2
      },
      {
        "feature": "polices-design-system",
        "featureName": "Polices du design system",
        "ticket": "04",
        "title": "Documentation, OpenAPI et validation manuelle",
        "estimatedMin": 50,
        "estimatedMax": 85,
        "actualAgentMin": 42.7,
        "status": "surestimé",
        "offByMin": -7.299999999999997
      }
    ],
    "maxAgentMin": 693.4
  },
  "tokens": {
    "available": true,
    "period": {
      "start": "2026-12-20",
      "end": "2026-12-28",
      "days": 9
    },
    "totals": {
      "input": 42978191,
      "output": 10393494,
      "cacheRead": 2223721024,
      "cacheCreate": 11008,
      "messages": 9823,
      "total": 2277103717
    },
    "days": [
      {
        "date": "2026-12-20",
        "input": 6583952,
        "output": 624932,
        "cacheRead": 109424384,
        "cacheCreate": 0,
        "messages": 677,
        "total": 116633268
      },
      {
        "date": "2026-12-21",
        "input": 6134575,
        "output": 1629553,
        "cacheRead": 205615808,
        "cacheCreate": 11008,
        "messages": 1251,
        "total": 213390944
      },
      {
        "date": "2026-12-22",
        "input": 4983385,
        "output": 1518133,
        "cacheRead": 241033088,
        "cacheCreate": 0,
        "messages": 1394,
        "total": 247534606
      },
      {
        "date": "2026-12-23",
        "input": 3801319,
        "output": 736929,
        "cacheRead": 311193344,
        "cacheCreate": 0,
        "messages": 764,
        "total": 315731592
      },
      {
        "date": "2026-12-24",
        "input": 4360031,
        "output": 1408747,
        "cacheRead": 236539904,
        "cacheCreate": 0,
        "messages": 1380,
        "total": 242308682
      },
      {
        "date": "2026-12-25",
        "input": 2604287,
        "output": 843949,
        "cacheRead": 241867520,
        "cacheCreate": 0,
        "messages": 951,
        "total": 245315756
      },
      {
        "date": "2026-12-26",
        "input": 5376845,
        "output": 1455593,
        "cacheRead": 390007552,
        "cacheCreate": 0,
        "messages": 1388,
        "total": 396839990
      },
      {
        "date": "2026-12-27",
        "input": 4191052,
        "output": 1156348,
        "cacheRead": 292050176,
        "cacheCreate": 0,
        "messages": 1086,
        "total": 297397576
      },
      {
        "date": "2026-12-28",
        "input": 4942745,
        "output": 1019310,
        "cacheRead": 195989248,
        "cacheCreate": 0,
        "messages": 932,
        "total": 201951303
      }
    ],
    "models": [
      {
        "model": "deepseek-v4.1-flash",
        "input": 36694275,
        "output": 9874517,
        "cacheRead": 2122702080,
        "cacheCreate": 0,
        "messages": 9254,
        "total": 2169270872
      },
      {
        "model": "deepseek-v4.1-flash-fast",
        "input": 6264347,
        "output": 514272,
        "cacheRead": 100986240,
        "cacheCreate": 0,
        "messages": 561,
        "total": 107764859
      },
      {
        "model": "glm-5.3",
        "input": 19034,
        "output": 691,
        "cacheRead": 19904,
        "cacheCreate": 0,
        "messages": 2,
        "total": 39629
      },
      {
        "model": "kimi-k3.1-pro",
        "input": 535,
        "output": 4014,
        "cacheRead": 12800,
        "cacheCreate": 11008,
        "messages": 3,
        "total": 28357
      }
    ],
    "sessions": {
      "total": 17,
      "main": 2,
      "subagents": 15,
      "withCost": 16,
      "withoutCost": 1
    },
    "cost": {
      "usd": 1017.01,
      "available": true,
      "partial": true
    }
  },
  "repository": {
    "commits": 92,
    "firstCommit": {
      "hash": "7a99698",
      "date": "2026-12-20T15:56:04+01:00",
      "subject": "feat(socle): initialise le monorepo, Docker Compose et la CI bloquante (ticket 01)"
    },
    "lastCommit": {
      "hash": "c5e9e0a",
      "date": "2026-12-28T22:45:39+01:00",
      "subject": "chore(scratch): organise le tracker local par lot et retire le suivi du ticket 04"
    },
    "recentCommits": [
      {
        "hash": "c5e9e0a",
        "date": "2026-12-28T22:45:39+01:00",
        "subject": "chore(scratch): organise le tracker local par lot et retire le suivi du ticket 04"
      },
      {
        "hash": "9179fab",
        "date": "2026-12-28T21:14:48+01:00",
        "subject": "chore(parallel-tickets): stabilise les tests Web volumineux"
      },
      {
        "hash": "98b17fc",
        "date": "2026-12-28T21:46:37+01:00",
        "subject": "fix(design-system): corrige l’affichage du tableau des thèmes"
      },
      {
        "hash": "49fff66",
        "date": "2026-12-28T21:46:36+01:00",
        "subject": "fix(audit): affiche les événements d’audit des polices du design system"
      },
      {
        "hash": "590101a",
        "date": "2026-12-28T16:33:37+01:00",
        "subject": "docs(design-system): documente les polices administrées et la suppression élargie (ticket 04)"
      },
      {
        "hash": "6ad5a94",
        "date": "2026-12-28T14:54:42+01:00",
        "subject": "feat(design-system): élargit la suppression des thèmes hors défaut (ticket 03)"
      },
      {
        "hash": "a72150a",
        "date": "2026-12-28T13:37:56+01:00",
        "subject": "feat(design-system): administration des polices et suppression protégée (ticket 02)"
      },
      {
        "hash": "747d9e8",
        "date": "2026-12-28T12:08:01+01:00",
        "subject": "feat(design-system): socle des polices administrées et rendu dynamique (ticket 01)"
      }
    ],
    "trackedFiles": 894,
    "testFiles": 206,
    "adrFiles": 42,
    "migrations": 19,
    "docFiles": 75,
    "linesAdded": 123498,
    "linesDeleted": 7739
  }
};
