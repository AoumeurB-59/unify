package fr.unify.identity.infrastructure.rest;

import fr.unify.identity.application.AccountNotFoundException;
import fr.unify.identity.application.AccountSubjectConflictException;
import fr.unify.identity.application.IdentityProviderException;
import fr.unify.identity.application.InvitationAlreadyAcceptedException;
import fr.unify.identity.application.InvitationValidationException;
import fr.unify.identity.application.PersonNotFoundException;
import fr.unify.identity.application.UserAccountAlreadyExistsForPersonException;
import fr.unify.shared.infrastructure.rest.ApiError;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/** Traduit les erreurs du contexte identité en codes stables et statuts HTTP. */
@RestControllerAdvice
public class IdentityExceptionHandler {

  public static final String VALIDATION_ERROR = "VALIDATION_ERROR";
  public static final String ACCOUNT_NOT_FOUND = "ACCOUNT_NOT_FOUND";
  public static final String PERSON_NOT_FOUND = "PERSON_NOT_FOUND";
  public static final String ACCOUNT_ALREADY_EXISTS_FOR_PERSON =
      "ACCOUNT_ALREADY_EXISTS_FOR_PERSON";
  public static final String ACCOUNT_CONFLICT = "ACCOUNT_CONFLICT";
  public static final String INVITATION_ALREADY_ACCEPTED = "INVITATION_ALREADY_ACCEPTED";
  public static final String IDENTITY_PROVIDER_UNAVAILABLE = "IDENTITY_PROVIDER_UNAVAILABLE";

  @ExceptionHandler(AccountNotFoundException.class)
  ResponseEntity<ApiError> handleNotFound(AccountNotFoundException exception) {
    return ResponseEntity.status(HttpStatus.NOT_FOUND)
        .body(ApiError.of(ACCOUNT_NOT_FOUND, "Compte utilisateur introuvable."));
  }

  @ExceptionHandler(PersonNotFoundException.class)
  ResponseEntity<ApiError> handlePersonNotFound(PersonNotFoundException exception) {
    return ResponseEntity.status(HttpStatus.NOT_FOUND)
        .body(ApiError.of(PERSON_NOT_FOUND, "Personne introuvable."));
  }

  @ExceptionHandler(InvitationValidationException.class)
  ResponseEntity<ApiError> handleValidation(InvitationValidationException exception) {
    List<ApiError.FieldError> details =
        exception.errors().stream()
            .map(error -> new ApiError.FieldError(error.field(), error.code()))
            .toList();
    return ResponseEntity.badRequest()
        .body(new ApiError(VALIDATION_ERROR, "La requête contient des champs invalides.", details));
  }

  @ExceptionHandler(UserAccountAlreadyExistsForPersonException.class)
  ResponseEntity<ApiError> handleAlreadyExists(
      UserAccountAlreadyExistsForPersonException exception) {
    return ResponseEntity.status(HttpStatus.CONFLICT)
        .body(
            ApiError.of(
                ACCOUNT_ALREADY_EXISTS_FOR_PERSON,
                "Un Compte utilisateur existe déjà pour cette Personne."));
  }

  @ExceptionHandler(AccountSubjectConflictException.class)
  ResponseEntity<ApiError> handleSubjectConflict(AccountSubjectConflictException exception) {
    return ResponseEntity.status(HttpStatus.CONFLICT)
        .body(
            ApiError.of(ACCOUNT_CONFLICT, "Ce compte est déjà lié à un autre Compte utilisateur."));
  }

  @ExceptionHandler(InvitationAlreadyAcceptedException.class)
  ResponseEntity<ApiError> handleAlreadyAccepted(InvitationAlreadyAcceptedException exception) {
    return ResponseEntity.status(HttpStatus.CONFLICT)
        .body(ApiError.of(INVITATION_ALREADY_ACCEPTED, "L'invitation a déjà été acceptée."));
  }

  @ExceptionHandler(IdentityProviderException.class)
  ResponseEntity<ApiError> handleIdentityProvider(IdentityProviderException exception) {
    return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
        .body(
            ApiError.of(
                IDENTITY_PROVIDER_UNAVAILABLE,
                "Le fournisseur d'identité est indisponible ; la demande n'a pas pu être traitée."));
  }
}
