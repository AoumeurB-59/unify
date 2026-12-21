package fr.unify.shared.infrastructure.rest;

import fr.unify.shared.application.AccessDeniedException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

/**
 * Traduit les erreurs transverses (corps illisible, paramètre mal typé, accès refusé) en codes
 * stables.
 */
@RestControllerAdvice
public class ApiExceptionHandler {

  public static final String INVALID_REQUEST = "INVALID_REQUEST";
  public static final String ACCESS_DENIED = "ACCESS_DENIED";

  @ExceptionHandler({
    HttpMessageNotReadableException.class,
    MethodArgumentTypeMismatchException.class
  })
  ResponseEntity<ApiError> handleInvalidRequest(Exception exception) {
    return ResponseEntity.badRequest()
        .body(ApiError.of(INVALID_REQUEST, "La requête est mal formée."));
  }

  @ExceptionHandler(AccessDeniedException.class)
  ResponseEntity<ApiError> handleAccessDenied(AccessDeniedException exception) {
    return ResponseEntity.status(HttpStatus.FORBIDDEN)
        .body(ApiError.of(ACCESS_DENIED, "Accès refusé."));
  }
}
