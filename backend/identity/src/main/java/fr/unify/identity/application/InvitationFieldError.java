package fr.unify.identity.application;

import java.util.Objects;

/** Erreur de validation d'un champ d'une demande d'invitation, exposée avec un code stable. */
public record InvitationFieldError(String field, String code) {

  public InvitationFieldError {
    Objects.requireNonNull(field, "field");
    Objects.requireNonNull(code, "code");
  }
}
