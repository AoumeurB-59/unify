package fr.unify.identity.infrastructure.rest;

import fr.unify.identity.application.AuditValidationException;
import fr.unify.shared.infrastructure.rest.ApiError;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/** Traduit les erreurs de validation de la consultation du journal d'audit en 400 stable. */
@RestControllerAdvice
public class AuditExceptionHandler {

  public static final String VALIDATION_ERROR = "VALIDATION_ERROR";

  @ExceptionHandler(AuditValidationException.class)
  ResponseEntity<ApiError> handleValidation(AuditValidationException exception) {
    List<ApiError.FieldError> details =
        exception.errors().stream()
            .map(error -> new ApiError.FieldError(error.field(), error.code()))
            .toList();
    return ResponseEntity.badRequest()
        .body(new ApiError(VALIDATION_ERROR, "La requête contient des champs invalides.", details));
  }
}
