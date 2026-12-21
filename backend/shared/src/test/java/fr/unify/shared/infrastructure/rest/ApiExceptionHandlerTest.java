package fr.unify.shared.infrastructure.rest;

import static org.assertj.core.api.Assertions.assertThat;

import fr.unify.shared.application.AccessDeniedException;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

class ApiExceptionHandlerTest {

  private final ApiExceptionHandler handler = new ApiExceptionHandler();

  @Test
  void translatesUnreadableBodyToInvalidRequest() {
    ResponseEntity<ApiError> response =
        handler.handleInvalidRequest(new HttpMessageNotReadableException("JSON illisible", null));

    assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
    assertThat(response.getBody())
        .isEqualTo(ApiError.of("INVALID_REQUEST", "La requête est mal formée."));
  }

  @Test
  void translatesTypeMismatchToInvalidRequest() {
    ResponseEntity<ApiError> response =
        handler.handleInvalidRequest(
            new MethodArgumentTypeMismatchException(1, int.class, "n", null, null));

    assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
    assertThat(response.getBody().code()).isEqualTo("INVALID_REQUEST");
  }

  @Test
  void translatesAccessDeniedToForbiddenWithStableCode() {
    ResponseEntity<ApiError> response =
        handler.handleAccessDenied(new AccessDeniedException("Permission requise"));

    assertThat(response.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
    assertThat(response.getBody()).isEqualTo(ApiError.of("ACCESS_DENIED", "Accès refusé."));
  }

  @Test
  void normalizesMissingDetailsToEmptyList() {
    ApiError error = new ApiError("CODE", "message", null);

    assertThat(error.details()).isEqualTo(List.of());
  }
}
