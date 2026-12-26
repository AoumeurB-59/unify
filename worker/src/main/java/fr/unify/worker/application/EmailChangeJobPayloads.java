package fr.unify.worker.application;

import fr.unify.shared.application.EmailChangeJobs;
import fr.unify.worker.domain.Job;
import java.util.UUID;

/** Extraction de l'identifiant de demande porté par la charge utile minimale d'un job. */
final class EmailChangeJobPayloads {

  private EmailChangeJobPayloads() {}

  static UUID requestId(Job job) {
    String raw = job.payload().get(EmailChangeJobs.REQUEST_ID);
    if (raw == null || raw.isBlank()) {
      throw new IllegalArgumentException(
          "Identifiant de demande absent de la charge utile du job " + job.id());
    }
    try {
      return UUID.fromString(raw);
    } catch (IllegalArgumentException exception) {
      throw new IllegalArgumentException(
          "Identifiant de demande invalide dans la charge utile du job " + job.id(), exception);
    }
  }
}
