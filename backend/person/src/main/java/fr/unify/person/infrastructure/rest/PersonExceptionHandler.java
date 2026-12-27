package fr.unify.person.infrastructure.rest;

import fr.unify.person.application.DuplicatePersonEmailException;
import fr.unify.person.application.PersonIdentityProviderUnavailableException;
import fr.unify.person.application.PersonNotFoundException;
import fr.unify.person.domain.PersonAnonymizedException;
import fr.unify.person.domain.PersonValidationException;
import fr.unify.shared.infrastructure.rest.ApiError;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/** Traduit les erreurs du contexte Personne en codes stables et statuts HTTP. */
@RestControllerAdvice
public class PersonExceptionHandler {

  public static final String VALIDATION_ERROR = "VALIDATION_ERROR";
  public static final String PERSON_NOT_FOUND = "PERSON_NOT_FOUND";
  public static final String PERSON_EMAIL_ALREADY_EXISTS = "PERSON_EMAIL_ALREADY_EXISTS";
  public static final String PERSON_ANONYMIZED = "PERSON_ANONYMIZED";
  public static final String IDENTITY_PROVIDER_UNAVAILABLE = "IDENTITY_PROVIDER_UNAVAILABLE";

  @ExceptionHandler(PersonValidationException.class)
  ResponseEntity<ApiError> handleValidation(PersonValidationException exception) {
    List<ApiError.FieldError> details =
        exception.errors().stream()
            .map(error -> new ApiError.FieldError(error.field(), error.code()))
            .toList();
    return ResponseEntity.badRequest()
        .body(new ApiError(VALIDATION_ERROR, "La requête contient des champs invalides.", details));
  }

  @ExceptionHandler(PersonNotFoundException.class)
  ResponseEntity<ApiError> handleNotFound(PersonNotFoundException exception) {
    return ResponseEntity.status(HttpStatus.NOT_FOUND)
        .body(ApiError.of(PERSON_NOT_FOUND, "Personne introuvable."));
  }

  @ExceptionHandler(DuplicatePersonEmailException.class)
  ResponseEntity<ApiError> handleDuplicateEmail(DuplicatePersonEmailException exception) {
    return ResponseEntity.status(HttpStatus.CONFLICT)
        .body(
            ApiError.of(PERSON_EMAIL_ALREADY_EXISTS, "Une Personne avec cet e-mail existe déjà."));
  }

  @ExceptionHandler(PersonAnonymizedException.class)
  ResponseEntity<ApiError> handleAnonymized(PersonAnonymizedException exception) {
    return ResponseEntity.status(HttpStatus.CONFLICT)
        .body(
            ApiError.of(
                PERSON_ANONYMIZED,
                "Cette Personne a été anonymisée et ne peut plus être modifiée."));
  }

  @ExceptionHandler(PersonIdentityProviderUnavailableException.class)
  ResponseEntity<ApiError> handleIdentityProviderUnavailable(
      PersonIdentityProviderUnavailableException exception) {
    return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
        .body(
            ApiError.of(
                IDENTITY_PROVIDER_UNAVAILABLE,
                "Le fournisseur d'identité est indisponible ; la demande n'a pas pu être traitée."));
  }
}
