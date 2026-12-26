package fr.unify.worker.application;

import fr.unify.shared.application.EmailChangeJobType;
import fr.unify.worker.domain.EmailChangeRequest;
import fr.unify.worker.domain.EmailChangeToken;
import fr.unify.worker.domain.Job;
import java.time.Clock;
import java.time.Instant;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * Traite un job de vérification d'un changement d'e-mail (ADR 0040) : relit la demande, l'ignore si
 * elle a été supprimée, remplacée ou est expirée, génère un jeton aléatoire fort de 256 bits,
 * n'enregistre que son empreinte SHA-256 sur la demande puis envoie le lien de vérification à la
 * nouvelle adresse dans la langue demandée. Une reprise génère un nouveau jeton qui remplace le
 * précédent ; une anomalie SMTP laisse le job en échec pour reprise bornée par {@code
 * max_attempts}.
 */
public final class EmailChangeVerificationJobHandler implements JobHandler {

  private final EmailChangeRequestRepository repository;
  private final EmailChangeMailSender mailSender;
  private final Clock clock;
  private final WorkerLog log;

  public EmailChangeVerificationJobHandler(
      EmailChangeRequestRepository repository,
      EmailChangeMailSender mailSender,
      Clock clock,
      WorkerLog log) {
    this.repository = Objects.requireNonNull(repository, "repository");
    this.mailSender = Objects.requireNonNull(mailSender, "mailSender");
    this.clock = Objects.requireNonNull(clock, "clock");
    this.log = Objects.requireNonNull(log, "log");
  }

  @Override
  public String type() {
    return EmailChangeJobType.EMAIL_CHANGE_VERIFICATION.name();
  }

  @Override
  public void handle(Job job) {
    UUID requestId = EmailChangeJobPayloads.requestId(job);
    Instant now = clock.instant();
    repository.deleteExpired(now);
    Optional<EmailChangeRequest> found = repository.findById(requestId);
    if (found.isEmpty() || found.get().isExpiredAt(now)) {
      log.info(
          "Vérification du changement d'e-mail {} ignorée : demande absente ou expirée.",
          requestId);
      return;
    }
    EmailChangeRequest request = found.get();
    String token = EmailChangeToken.generate();
    String tokenHash = EmailChangeToken.hash(token);
    if (!repository.recordTokenHash(request.id(), tokenHash, now)) {
      log.info(
          "Vérification du changement d'e-mail {} ignorée : demande supprimée ou expirée.",
          requestId);
      return;
    }
    mailSender.sendVerification(request.newEmail(), request.language(), token);
  }
}
