package fr.unify.shared.infrastructure.rest;

import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

/** Traduit les erreurs de liaison HTTP (corps illisible, paramètre mal typé) en erreur stable. */
@RestControllerAdvice
public class ApiExceptionHandler {

  public static final String INVALID_REQUEST = "INVALID_REQUEST";

  @ExceptionHandler({
    HttpMessageNotReadableException.class,
    MethodArgumentTypeMismatchException.class
  })
  ResponseEntity<ApiError> handleInvalidRequest(Exception exception) {
    return ResponseEntity.badRequest()
        .body(ApiError.of(INVALID_REQUEST, "La requête est mal formée."));
  }
}
