package fr.unify.person.application;

import java.util.Optional;
import java.util.UUID;

/** Port sortant de lecture de la demande de changement d'e-mail en attente d'une Personne. */
public interface PersonPendingEmailPort {

  Optional<PendingEmailChangeView> findByPersonId(UUID personId);
}
