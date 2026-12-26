package fr.unify.identity.application;

import java.time.Clock;
import java.time.Instant;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * Lecture de la demande de changement d'e-mail en attente et non expirée d'une Personne, partagée
 * par les réponses de profil (`GET /api/v1/me` et mise à jour du profil).
 */
public final class PendingEmailChangeLookup {

  private final EmailChangeRequestRepository repository;
  private final Clock clock;

  public PendingEmailChangeLookup(EmailChangeRequestRepository repository, Clock clock) {
    this.repository = Objects.requireNonNull(repository, "repository");
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  public Optional<PendingEmailChange> find(UUID personId) {
    Objects.requireNonNull(personId, "personId");
    Instant now = clock.instant();
    return repository
        .findByPersonId(personId)
        .filter(request -> !request.isExpiredAt(now))
        .map(request -> new PendingEmailChange(request.newEmail(), request.expiresAt()));
  }
}
