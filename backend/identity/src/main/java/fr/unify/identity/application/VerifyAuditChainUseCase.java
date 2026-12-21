package fr.unify.identity.application;

import fr.unify.identity.domain.AuditEntry;
import java.util.List;
import java.util.Objects;

/**
 * Cas d'usage de vérification de l'intégrité de la chaîne de hachage du journal d'audit : parcourt
 * les entrées par séquence croissante et signale la première entrée altérée ou rompue, sinon une
 * chaîne valide (ADR 0030).
 */
public final class VerifyAuditChainUseCase {

  private final AuditLogRepository repository;

  public VerifyAuditChainUseCase(AuditLogRepository repository) {
    this.repository = Objects.requireNonNull(repository, "repository");
  }

  public AuditChainVerification verify() {
    List<AuditEntry> entries = repository.findAllOrderedBySequence();
    String expectedPreviousHash = null;
    long checked = 0;
    for (AuditEntry entry : entries) {
      if (!Objects.equals(expectedPreviousHash, entry.previousHash())) {
        return AuditChainVerification.broken(
            checked, entry, "previous_hash ne correspond pas au hachage de l'entrée précédente");
      }
      String expectedHash = entry.recalculateHash();
      if (!expectedHash.equals(entry.hash())) {
        return AuditChainVerification.broken(
            checked, entry, "entry_hash ne correspond pas au contenu de l'entrée");
      }
      expectedPreviousHash = entry.hash();
      checked++;
    }
    return AuditChainVerification.valid(checked);
  }
}
