package fr.unify.identity.domain;

/**
 * Acteurs canoniques des écritures d'audit qui ne portent pas un sujet utilisateur authentifié
 * (commande système, requête anonyme) ou qui proviennent du fournisseur d'identité (ADR 0030, ADR
 * 0034).
 */
public final class AuditActors {

  /** Commande système ou traitement automatique (ex. amorçage du premier Administrateur). */
  public static final String SYSTEM = "system";

  /** Requête sans sujet authentifié. */
  public static final String ANONYMOUS = "anonymous";

  /** Événement d'authentification transmis par le listener SPI Keycloak (ADR 0034). */
  public static final String KEYCLOAK = "keycloak";

  private AuditActors() {}
}
