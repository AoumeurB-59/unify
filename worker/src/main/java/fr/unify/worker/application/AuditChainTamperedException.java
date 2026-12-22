package fr.unify.worker.application;

/**
 * Signalement d'une altération détectée dans la chaîne de hachage du journal d'audit (ADR 0030).
 */
public final class AuditChainTamperedException extends RuntimeException {

  public AuditChainTamperedException(String message) {
    super(message);
  }
}
