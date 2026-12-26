package fr.unify.identity.application;

import java.util.Optional;
import java.util.UUID;

/** Port sortant de lecture de l'e-mail courant et de l'état d'anonymisation d'une Personne. */
public interface PersonEmailDirectoryPort {

  Optional<PersonEmailInfo> findByPersonId(UUID personId);

  /** Indique si une autre Personne que {@code personId} possède déjà cette adresse normalisée. */
  boolean existsByEmailOtherThan(String email, UUID personId);
}
