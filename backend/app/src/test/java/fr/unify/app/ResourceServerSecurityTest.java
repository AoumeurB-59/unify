package fr.unify.app;

import static org.assertj.core.api.Assertions.assertThat;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.jwk.RSAKey;
import java.time.Instant;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.client.EntityExchangeResult;
import org.springframework.test.web.servlet.client.RestTestClient;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Testcontainers
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class ResourceServerSecurityTest {

  private static final TestIdentityServer IDENTITY = new TestIdentityServer();
  private static final RSAKey SIGNING_KEY = IDENTITY.signingKey();
  private static final RSAKey UNKNOWN_KEY =
      TestIdentityServer.generateRsaKey(TestIdentityServer.KEY_ID);
  private static final OtlpCaptureServer OTLP = new OtlpCaptureServer();

  @Container @ServiceConnection
  static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:17-alpine");

  @DynamicPropertySource
  static void properties(DynamicPropertyRegistry registry) {
    registry.add("management.opentelemetry.otlp.endpoint", OTLP::endpoint);
    registry.add("management.opentelemetry.tracing.export.schedule-delay", () -> "200ms");
    registry.add("management.opentelemetry.logging.export.schedule-delay", () -> "200ms");
    registry.add("management.otlp.metrics.export.step", () -> "1s");
    registry.add("spring.security.oauth2.resourceserver.jwt.issuer-uri", IDENTITY::issuer);
    registry.add("spring.security.oauth2.resourceserver.jwt.jwk-set-uri", IDENTITY::jwkSetUri);
  }

  @AfterAll
  static void closeServers() {
    OTLP.close();
    IDENTITY.close();
  }

  @LocalServerPort private int port;

  private RestTestClient restTestClient;

  @BeforeEach
  void setUp() {
    restTestClient = RestTestClient.bindToServer().baseUrl("http://localhost:" + port).build();
  }

  @Test
  void rejectsProtectedRequestWithoutToken() {
    EntityExchangeResult<String> response =
        restTestClient
            .get()
            .uri("/actuator/info")
            .exchange()
            .expectStatus()
            .isUnauthorized()
            .expectBody(String.class)
            .returnResult();

    assertThat(response.getStatus()).isEqualTo(HttpStatus.UNAUTHORIZED);
    assertThat(response.getResponseHeaders().getFirst(HttpHeaders.WWW_AUTHENTICATE))
        .startsWith("Bearer");
  }

  @Test
  void rejectsMalformedToken() {
    restTestClient
        .get()
        .uri("/actuator/info")
        .header(HttpHeaders.AUTHORIZATION, "Bearer not-a-jwt")
        .exchange()
        .expectStatus()
        .isUnauthorized();
  }

  @Test
  void rejectsExpiredToken() throws JOSEException {
    String token =
        signedToken(SIGNING_KEY, "unify-user", IDENTITY.issuer(), Instant.now().minusSeconds(60));

    restTestClient
        .get()
        .uri("/actuator/info")
        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
        .exchange()
        .expectStatus()
        .isUnauthorized();
  }

  @Test
  void rejectsTokenSignedByUnknownKey() throws JOSEException {
    String token =
        signedToken(UNKNOWN_KEY, "unify-user", IDENTITY.issuer(), Instant.now().plusSeconds(300));

    restTestClient
        .get()
        .uri("/actuator/info")
        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
        .exchange()
        .expectStatus()
        .isUnauthorized();
  }

  @Test
  void rejectsTokenFromAnotherIssuer() throws JOSEException {
    String token =
        signedToken(
            SIGNING_KEY,
            "unify-user",
            "http://localhost:9999/realms/autre",
            Instant.now().plusSeconds(300));

    restTestClient
        .get()
        .uri("/actuator/info")
        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
        .exchange()
        .expectStatus()
        .isUnauthorized();
  }

  @Test
  void acceptsValidSignedToken() throws JOSEException {
    String token =
        signedToken(SIGNING_KEY, "unify-user", IDENTITY.issuer(), Instant.now().plusSeconds(300));

    restTestClient
        .get()
        .uri("/actuator/info")
        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
        .exchange()
        .expectStatus()
        .isOk();
  }

  @Test
  void keepsPublicEndpointsReachableWithoutToken() {
    restTestClient.get().uri("/api/v1/health").exchange().expectStatus().isOk();
    restTestClient.get().uri("/actuator/health/readiness").exchange().expectStatus().isOk();
    restTestClient.get().uri("/v3/api-docs").exchange().expectStatus().isOk();
  }

  @Test
  void allowsCorsPreflightFromWebApplication() {
    EntityExchangeResult<String> response =
        restTestClient
            .options()
            .uri("/actuator/info")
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

  private static String signedToken(RSAKey key, String subject, String issuer, Instant expiration)
      throws JOSEException {
    return TestIdentityServer.signedToken(key, subject, issuer, expiration);
  }
}
