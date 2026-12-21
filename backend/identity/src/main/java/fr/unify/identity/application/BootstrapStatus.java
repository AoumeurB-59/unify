package fr.unify.identity.application;

/** Résultat de la commande d'amorçage du premier Administrateur (ADR 0032). */
public enum BootstrapStatus {
  /** Le premier Compte Administrateur a été créé dans Keycloak et dans l'application. */
  CREATED,
  /** Un Compte Administrateur existait déjà : aucun doublon n'a été créé. */
  ALREADY_INITIALIZED
}
