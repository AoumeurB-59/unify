package fr.unify.identity.application;

import java.util.Optional;
import java.util.UUID;

/** Port sortant de résolution d'une Personne rattachée à un Compte utilisateur. */
public interface PersonDirectoryPort {

  Optional<PersonSummary> findById(UUID personId);
}
