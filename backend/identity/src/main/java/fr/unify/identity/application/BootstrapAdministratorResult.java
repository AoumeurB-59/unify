package fr.unify.identity.application;

import java.util.Objects;
import java.util.UUID;

/** État observable du premier Administrateur après exécution de la commande d'amorçage. */
public record BootstrapAdministratorResult(
    BootstrapStatus status, UUID accountId, UUID personId, String subject) {

  public BootstrapAdministratorResult {
    Objects.requireNonNull(status, "status");
    Objects.requireNonNull(accountId, "accountId");
    Objects.requireNonNull(personId, "personId");
    Objects.requireNonNull(subject, "subject");
  }
}
