package fr.unify.identity.application;

import java.util.Optional;

/** Port sortant fournissant le sujet Keycloak {@code sub} de l'utilisateur authentifié courant. */
public interface CurrentSubjectPort {

  Optional<String> currentSubject();
}
