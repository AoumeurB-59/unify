package fr.unify.shared.infrastructure.security;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.test.web.servlet.client.EntityExchangeResult;
import org.springframework.test.web.servlet.client.RestTestClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@SpringBootTest(
    classes = SecurityConfigurationTest.TestApplication.class,
    webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = "unify.security.cors.allowed-origins=http://localhost:5173")
class SecurityConfigurationTest {

  @LocalServerPort private int port;

  private RestTestClient restTestClient;

  @BeforeEach
  void setUp() {
    restTestClient = RestTestClient.bindToServer().baseUrl("http://localhost:" + port).build();
  }

  @Test
  void allowsPublicEndpointsWithoutToken() {
    restTestClient.get().uri("/api/v1/health").exchange().expectStatus().isOk();
    restTestClient.get().uri("/api/v1/design-system/catalog").exchange().expectStatus().isOk();
    restTestClient.get().uri("/v3/api-docs").exchange().expectStatus().isOk();
    restTestClient.get().uri("/actuator/health/readiness").exchange().expectStatus().isOk();
  }

  @Test
  void requiresAuthenticationOnOtherEndpoints() {
    restTestClient.get().uri("/api/v1/private").exchange().expectStatus().isUnauthorized();
  }

  @Test
  void doesNotExposeSwaggerUiAsPublicEndpoint() {
    restTestClient.get().uri("/swagger-ui.html").exchange().expectStatus().isUnauthorized();
    restTestClient.get().uri("/swagger-ui/index.html").exchange().expectStatus().isUnauthorized();
  }

  @Test
  void acceptsBearerTokenOnProtectedEndpoint() {
    restTestClient
        .get()
        .uri("/api/v1/private")
        .header(HttpHeaders.AUTHORIZATION, "Bearer valid-token")
        .exchange()
        .expectStatus()
        .isOk();
  }

  @Test
  void rejectsInvalidBearerToken() {
    restTestClient
        .get()
        .uri("/api/v1/private")
        .header(HttpHeaders.AUTHORIZATION, "Bearer invalid-token")
        .exchange()
        .expectStatus()
        .isUnauthorized();
  }

  @Test
  void allowsCorsPreflightFromConfiguredOrigin() {
    EntityExchangeResult<String> response =
        restTestClient
            .options()
            .uri("/api/v1/private")
            .header(HttpHeaders.ORIGIN, "http://localhost:5173")
            .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "GET")
            .exchange()
            .expectStatus()
            .isOk()
            .expectBody(String.class)
            .returnResult();

    assertThat(response.getResponseHeaders().getFirst(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN))
        .isEqualTo("http://localhost:5173");
  }

  @SpringBootConfiguration
  @EnableAutoConfiguration
  @Import({SecurityConfiguration.class, TestController.class})
  static class TestApplication {

    @Bean
    JwtDecoder jwtDecoder() {
      return token -> {
        if (!"valid-token".equals(token)) {
          throw new JwtException("Jeton invalide");
        }
        return Jwt.withTokenValue(token).header("alg", "none").subject("test-user").build();
      };
    }
  }

  @RestController
  static class TestController {

    @GetMapping("/api/v1/health")
    String health() {
      return "UP";
    }

    @GetMapping("/api/v1/design-system/catalog")
    String catalog() {
      return "{}";
    }

    @GetMapping("/v3/api-docs")
    String apiDocs() {
      return "{}";
    }

    @GetMapping("/api/v1/private")
    String privateEndpoint() {
      return "private";
    }

    @GetMapping("/actuator/health/readiness")
    String readiness() {
      return "UP";
    }
  }
}
