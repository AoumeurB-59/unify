package fr.unify.identity.infrastructure.rest;

import fr.unify.identity.application.PermissionAlreadyGrantedException;
import fr.unify.identity.application.PermissionMatrixValidationException;
import fr.unify.identity.application.PermissionNotGrantedException;
import fr.unify.identity.application.ProtectedPermissionException;
import fr.unify.identity.application.UnknownPermissionException;
import fr.unify.shared.infrastructure.rest.ApiError;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/** Traduit les erreurs de la matrice des permissions en codes stables et statuts HTTP. */
@RestControllerAdvice
public class PermissionMatrixExceptionHandler {

  public static final String VALIDATION_ERROR = "VALIDATION_ERROR";
  public static final String UNKNOWN_PERMISSION = "UNKNOWN_PERMISSION";
  public static final String PROTECTED_PERMISSION = "PROTECTED_PERMISSION";
  public static final String PERMISSION_ALREADY_GRANTED = "PERMISSION_ALREADY_GRANTED";
  public static final String PERMISSION_NOT_GRANTED = "PERMISSION_NOT_GRANTED";

  @ExceptionHandler(PermissionMatrixValidationException.class)
  ResponseEntity<ApiError> handleValidation(PermissionMatrixValidationException exception) {
    List<ApiError.FieldError> details =
        exception.errors().stream()
            .map(error -> new ApiError.FieldError(error.field(), error.code()))
            .toList();
    return ResponseEntity.badRequest()
        .body(new ApiError(VALIDATION_ERROR, "La requête contient des champs invalides.", details));
  }

  @ExceptionHandler(UnknownPermissionException.class)
  ResponseEntity<ApiError> handleUnknownPermission(UnknownPermissionException exception) {
    return ResponseEntity.badRequest()
        .body(
            new ApiError(
                VALIDATION_ERROR,
                "La permission n'appartient pas au catalogue déclaré.",
                List.of(new ApiError.FieldError("permission", UNKNOWN_PERMISSION))));
  }

  @ExceptionHandler(ProtectedPermissionException.class)
  ResponseEntity<ApiError> handleProtectedPermission(ProtectedPermissionException exception) {
    return ResponseEntity.status(HttpStatus.CONFLICT)
        .body(
            ApiError.of(
                PROTECTED_PERMISSION,
                "Une permission nécessaire au module identité ne peut pas être retirée."));
  }

  @ExceptionHandler(PermissionAlreadyGrantedException.class)
  ResponseEntity<ApiError> handleAlreadyGranted(PermissionAlreadyGrantedException exception) {
    return ResponseEntity.status(HttpStatus.CONFLICT)
        .body(ApiError.of(PERMISSION_ALREADY_GRANTED, "La permission est déjà accordée."));
  }

  @ExceptionHandler(PermissionNotGrantedException.class)
  ResponseEntity<ApiError> handleNotGranted(PermissionNotGrantedException exception) {
    return ResponseEntity.status(HttpStatus.CONFLICT)
        .body(ApiError.of(PERMISSION_NOT_GRANTED, "La permission n'est pas accordée."));
  }
}
