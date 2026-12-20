package fr.unify.app;

import static org.assertj.core.api.Assertions.assertThat;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JOSEObjectType;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.NoSuchAlgorithmException;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;
import java.time.Instant;
import java.util.Date;
import java.util.UUID;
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

  private static final String KEY_ID = "unify-test-key";
  private static final RSAKey SIGNING_KEY = generateRsaKey(KEY_ID);
  private static final RSAKey UNKNOWN_KEY = generateRsaKey(KEY_ID);
  private static final StubIdentityServer IDENTITY = new StubIdentityServer(SIGNING_KEY);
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
    JWSHeader header =
        new JWSHeader.Builder(JWSAlgorithm.RS256)
            .keyID(key.getKeyID())
            .type(JOSEObjectType.JWT)
            .build();
    JWTClaimsSet claims =
        new JWTClaimsSet.Builder()
            .issuer(issuer)
            .subject(subject)
            .audience("account")
            .issueTime(Date.from(Instant.now().minusSeconds(10)))
            .expirationTime(Date.from(expiration))
            .jwtID(UUID.randomUUID().toString())
            .claim("preferred_username", "utilisateur@example.test")
            .claim("email", "utilisateur@example.test")
            .build();
    SignedJWT jwt = new SignedJWT(header, claims);
    jwt.sign(new RSASSASigner((RSAPrivateKey) key.toRSAPrivateKey()));
    return jwt.serialize();
  }

  private static RSAKey generateRsaKey(String keyId) {
    try {
      KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
      generator.initialize(2048);
      KeyPair pair = generator.generateKeyPair();
      return new RSAKey.Builder((RSAPublicKey) pair.getPublic())
          .privateKey((RSAPrivateKey) pair.getPrivate())
          .keyID(keyId)
          .build();
    } catch (NoSuchAlgorithmException exception) {
      throw new IllegalStateException("RSA indisponible", exception);
    }
  }

  private static final class StubIdentityServer implements AutoCloseable {

    private final HttpServer server;
    private final String baseUrl;

    StubIdentityServer(RSAKey key) {
      try {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
      } catch (IOException exception) {
        throw new IllegalStateException(
            "Impossible de démarrer le serveur d'identité de test", exception);
      }
      baseUrl = "http://127.0.0.1:" + server.getAddress().getPort();
      server.createContext(
          "/realms/unify/.well-known/openid-configuration",
          exchange -> {
            String body =
                """
                {"issuer":"%s","jwks_uri":"%s"}
                """
                    .formatted(issuer(), jwkSetUri());
            respond(exchange, body);
          });
      server.createContext(
          "/realms/unify/protocol/openid-connect/certs",
          exchange -> {
            String body = new JWKSet(key.toPublicJWK()).toString();
            respond(exchange, body);
          });
      server.start();
    }

    String issuer() {
      return baseUrl + "/realms/unify";
    }

    String jwkSetUri() {
      return issuer() + "/protocol/openid-connect/certs";
    }

    private static void respond(com.sun.net.httpserver.HttpExchange exchange, String body)
        throws IOException {
      byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
      exchange.getResponseHeaders().add("Content-Type", "application/json");
      exchange.sendResponseHeaders(200, bytes.length);
      exchange.getResponseBody().write(bytes);
      exchange.close();
    }

    @Override
    public void close() {
      server.stop(0);
    }
  }
}
