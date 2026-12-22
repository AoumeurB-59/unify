package fr.unify.person.application;

import java.util.Optional;

/** Port sortant fournissant le sujet Keycloak {@code sub} de l'utilisateur authentifié courant. */
public interface CurrentActorPort {

  Optional<String> currentActor();
}
