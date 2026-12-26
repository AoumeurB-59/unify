package fr.unify.identity.application;

import fr.unify.identity.domain.EmailChangeRequest;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

/** Port sortant de persistance des demandes de changement d'e-mail en attente (ADR 0040). */
public interface EmailChangeRequestRepository {

  /** Enregistre une demande (ainsi qu'une seule demande par Personne existe). */
  EmailChangeRequest save(EmailChangeRequest request);

  Optional<EmailChangeRequest> findByPersonId(UUID personId);

  Optional<EmailChangeRequest> findByNewEmail(String newEmail);

  void deleteByPersonId(UUID personId);

  /** Supprime les demandes dont l'expiration est antérieure ou égale à {@code now}. */
  int deleteExpired(Instant now);
}
