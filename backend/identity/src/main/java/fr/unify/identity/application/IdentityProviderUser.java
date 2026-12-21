package fr.unify.identity.application;

import java.util.Objects;

/** Identité minimale d'un utilisateur à créer dans le fournisseur d'identité (API Admin). */
public record IdentityProviderUser(String email, String firstName, String lastName) {

  public IdentityProviderUser {
    Objects.requireNonNull(email, "email");
    Objects.requireNonNull(firstName, "firstName");
    Objects.requireNonNull(lastName, "lastName");
  }
}
