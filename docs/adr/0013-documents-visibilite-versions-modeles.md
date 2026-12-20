# Documents : Visibilité à trois niveaux, lien porteur unique, versions et modèles figés

La définition produit demandait une gestion documentaire avancée (catégories, versions, expirations, visibilité selon permissions, historique, téléchargement, suppression contrôlée, génération PDF FR/AR RTL) sans en fixer les règles. Nous avons décidé que chaque **Document** est rattaché à **une seule entité porteuse** par un lien typé obligatoire (Personne, Famille, Adhésion, Inscription, Activité, Événement…), qui détermine son périmètre, sans liens secondaires dans le MVP. Sa **Visibilité** est un choix explicite à trois niveaux — *Administration*, *Équipe* (administration et Intervenants en lien avec l'entité porteuse), *Famille* (administration, Intervenants concernés, la Personne et ses responsables légaux détenant l'**Autorisation de rattachement** *consultation*) — proposé par défaut par la **Catégorie** et surchargeable par l'administration avec trace ; les permissions et périmètres de base du **Profil** s'appliquent toujours en premier. Le **remplacement de fichier** ou la **régénération/correction explicite** d'un document généré crée une **nouvelle version** (auteur, date, motif), la version courante étant la dernière, sans jamais écraser les précédentes ni régénérer silencieusement. Son état est *Actif*, *Archivé* ou *Corbeille* ; la **purge physique** d'un Document en Corbeille n'a lieu que sur décision explicite et tracée de l'administration, jamais automatiquement, et les durées de conservation des **Traitements** peuvent la bloquer. Une **date d'expiration** facultative produit un état dérivé (*valide*, *expirant*, *expiré*) et des alertes avant échéance à délais configurables par Catégorie ; un Document expiré reste conservé et consultable, sans effacement ni blocage automatique. Les **Modèles de document** sont versionnés par Catégorie (français et arabe RTL : polices, mise en page) ; à la génération, la langue est choisie — par défaut la langue préférée de la Personne destinataire, sinon le français — et le Document généré fige la version du Modèle, la langue et les données. Le dépôt et la génération sont réservés à l'administration/au personnel habilité ; un **Intervenant** n'agit que dans son périmètre et selon les permissions de son Profil.

## Considered Options

- Visibilité par simple permission de profil sans niveaux par document : écarté — un même profil (ex. Intervenant ou responsable légal) ne doit voir que ce qui concerne son périmètre et le niveau prévu pour le document.
- Document rattaché à plusieurs entités : écarté pour le MVP — source d'ambiguïté pour le périmètre et la Visibilité ; une entité porteuse unique suffit.
- Suppression physique immédiate ou purge automatique à l'expiration : écarté — archivage/corbeille, purge sur décision explicite tracée, jamais automatique.
- Régénération silencieuse d'un PDF généré : écarté — instantané immuable ; toute correction crée une nouvelle version.
- Écrasement du fichier lors d'un remplacement : écarté — les versions précédentes sont conservées.

## Consequences

- La Visibilité d'un Document « Famille » suppose l'Autorisation de rattachement *consultation* du responsable légal ; sans elle, aucun accès.
- Un Document expiré ou archivé n'est jamais effacé par le seul passage du temps.
- Un Document généré référence toujours la version de Modèle et la langue utilisées.
