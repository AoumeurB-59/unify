package fr.unify.worker.application;

import fr.unify.identity.application.AuditChainVerification;
import fr.unify.identity.application.VerifyAuditChainUseCase;
import fr.unify.shared.application.PeriodicJobType;
import fr.unify.worker.domain.Job;
import java.util.Objects;

/**
 * Vérification périodique de l'intégrité de la chaîne de hachage du journal d'audit (ADR 0030). Une
 * chaîne valide journalise le nombre d'entrées contrôlées ; une altération est signalée par une
 * journalisation d'erreur et une exception qui fait échouer le job (et reste inscrite dans {@code
 * jobs.last_error}).
 */
public final class VerifyAuditChainJobHandler implements JobHandler {

  private final VerifyAuditChainUseCase verifyAuditChainUseCase;
  private final WorkerLog log;

  public VerifyAuditChainJobHandler(
      VerifyAuditChainUseCase verifyAuditChainUseCase, WorkerLog log) {
    this.verifyAuditChainUseCase =
        Objects.requireNonNull(verifyAuditChainUseCase, "verifyAuditChainUseCase");
    this.log = Objects.requireNonNull(log, "log");
  }

  @Override
  public String type() {
    return PeriodicJobType.VERIFY_AUDIT_CHAIN.name();
  }

  @Override
  public void handle(Job job) {
    AuditChainVerification verification = verifyAuditChainUseCase.verify();
    if (!verification.valid()) {
      String message =
          "Chaîne d'audit altérée : entrée à la séquence %d (id=%s, %s)."
              .formatted(
                  verification.brokenSequence(),
                  verification.brokenEntryId(),
                  verification.reason());
      log.error(message);
      throw new AuditChainTamperedException(message);
    }
    log.info("Chaîne d'audit valide : {} entrées vérifiées.", verification.checkedEntries());
  }
}
