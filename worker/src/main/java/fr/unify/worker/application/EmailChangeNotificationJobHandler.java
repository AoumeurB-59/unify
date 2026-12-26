package fr.unify.worker.application;

import fr.unify.shared.application.EmailChangeJobType;
import fr.unify.worker.domain.EmailChangeRequest;
import fr.unify.worker.domain.Job;
import java.time.Clock;
import java.time.Instant;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * Traite un job de notification d'un changement d'e-mail (ADR 0040) : relit la demande et l'adresse
 * actuelle de la Personne, ignore le job si la demande a été supprimée, remplacée ou est expirée,
 * puis envoie à l'ancienne adresse un message informatif sans lien ni jeton dans la langue
 * demandée.
 */
public final class EmailChangeNotificationJobHandler implements JobHandler {

  private final EmailChangeRequestRepository repository;
  private final EmailChangeMailSender mailSender;
  private final Clock clock;
  private final WorkerLog log;

  public EmailChangeNotificationJobHandler(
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
    return EmailChangeJobType.EMAIL_CHANGE_NOTIFICATION.name();
  }

  @Override
  public void handle(Job job) {
    UUID requestId = EmailChangeJobPayloads.requestId(job);
    Instant now = clock.instant();
    repository.deleteExpired(now);
    Optional<EmailChangeRequest> found = repository.findById(requestId);
    if (found.isEmpty() || found.get().isExpiredAt(now)) {
      log.info(
          "Notification du changement d'e-mail {} ignorée : demande absente ou expirée.",
          requestId);
      return;
    }
    EmailChangeRequest request = found.get();
    Optional<String> previousEmail = repository.findPersonEmail(request.personId());
    if (previousEmail.isEmpty() || previousEmail.get().isBlank()) {
      log.info(
          "Notification du changement d'e-mail {} ignorée : adresse précédente introuvable.",
          requestId);
      return;
    }
    mailSender.sendNotification(previousEmail.get(), request.language());
  }
}
