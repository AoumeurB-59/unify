package fr.unify.app;

import fr.unify.identity.application.AuditChainVerification;
import fr.unify.identity.application.VerifyAuditChainUseCase;
import java.util.Objects;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;

/**
 * Exécute la commande de vérification de la chaîne de hachage du journal d'audit (ADR 0030) lorsque
 * {@code unify.audit.verify.enabled=true} : journalise une chaîne valide, ou identifie l'entrée
 * altérée et échoue (code de sortie non nul).
 */
public final class AuditVerificationRunner implements ApplicationRunner {

  private static final Logger LOGGER = LoggerFactory.getLogger(AuditVerificationRunner.class);

  private final VerifyAuditChainUseCase useCase;

  public AuditVerificationRunner(VerifyAuditChainUseCase useCase) {
    this.useCase = Objects.requireNonNull(useCase, "useCase");
  }

  @Override
  public void run(ApplicationArguments args) {
    AuditChainVerification result = useCase.verify();
    if (result.valid()) {
      LOGGER.info("Chaîne d'audit valide : {} entrées vérifiées.", result.checkedEntries());
      return;
    }
    String message =
        "Chaîne d'audit invalide : entrée altérée à la séquence %d (id=%s, %s)."
            .formatted(result.brokenSequence(), result.brokenEntryId(), result.reason());
    LOGGER.error(message);
    throw new IllegalStateException(message);
  }
}
