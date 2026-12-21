package fr.unify.identity.domain;

/** Acteurs canoniques des écritures d'audit sans utilisateur authentifié (ADR 0030). */
public final class AuditActors {

  /** Commande système ou traitement automatique (ex. amorçage du premier Administrateur). */
  public static final String SYSTEM = "system";

  /** Requête sans sujet authentifié. */
  public static final String ANONYMOUS = "anonymous";

  private AuditActors() {}
}
