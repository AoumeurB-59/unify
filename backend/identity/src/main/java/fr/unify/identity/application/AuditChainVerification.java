package fr.unify.identity.application;

import fr.unify.identity.domain.AuditEntry;
import java.util.UUID;

/**
 * Résultat de la vérification d'intégrité de la chaîne de hachage du journal d'audit (ADR 0030).
 */
public record AuditChainVerification(
    boolean valid, long checkedEntries, Long brokenSequence, UUID brokenEntryId, String reason) {

  public static AuditChainVerification valid(long checkedEntries) {
    return new AuditChainVerification(true, checkedEntries, null, null, null);
  }

  public static AuditChainVerification broken(
      long checkedEntries, AuditEntry entry, String reason) {
    return new AuditChainVerification(false, checkedEntries, entry.sequence(), entry.id(), reason);
  }
}
