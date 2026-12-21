package fr.unify.identity.infrastructure.rest;

import fr.unify.identity.application.AccountNotFoundException;
import fr.unify.shared.infrastructure.rest.ApiError;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/** Traduit les erreurs du contexte identité en codes stables et statuts HTTP. */
@RestControllerAdvice
public class IdentityExceptionHandler {

  public static final String ACCOUNT_NOT_FOUND = "ACCOUNT_NOT_FOUND";

  @ExceptionHandler(AccountNotFoundException.class)
  ResponseEntity<ApiError> handleNotFound(AccountNotFoundException exception) {
    return ResponseEntity.status(HttpStatus.NOT_FOUND)
        .body(ApiError.of(ACCOUNT_NOT_FOUND, "Compte utilisateur introuvable."));
  }
}
