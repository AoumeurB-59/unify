package fr.unify.identity.application;

import java.time.Clock;
import java.util.Objects;
import java.util.UUID;

/**
 * Cas d'usage de vérification de disponibilité d'une adresse e-mail pour la modification directe de
 * la Personne sans Compte utilisateur (ADR 0040) : l'adresse ne doit être ciblée par aucune demande
 * en attente d'une autre Personne ni détenue par un utilisateur Keycloak. Les demandes expirées
 * sont purgées opportunément avant le contrôle.
 */
public class PersonEmailAvailabilityUseCase {

  private final EmailChangeRequestRepository requests;
  private final IdentityProviderPort identityProvider;
  private final Clock clock;

  public PersonEmailAvailabilityUseCase(
      EmailChangeRequestRepository requests, IdentityProviderPort identityProvider, Clock clock) {
    this.requests = Objects.requireNonNull(requests, "requests");
    this.identityProvider = Objects.requireNonNull(identityProvider, "identityProvider");
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  public boolean isTakenOutsidePerson(String email, UUID excludingPersonId) {
    Objects.requireNonNull(email, "email");
    Objects.requireNonNull(excludingPersonId, "excludingPersonId");
    requests.deleteExpired(clock.instant());
    boolean targetedByAnotherRequest =
        requests.findByNewEmail(email).stream()
            .anyMatch(request -> !request.personId().equals(excludingPersonId));
    if (targetedByAnotherRequest) {
      return true;
    }
    return identityProvider.findUserByEmail(email).isPresent();
  }
}
