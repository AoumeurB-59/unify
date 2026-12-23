package fr.unify.shared.infrastructure.security;

import static org.assertj.core.api.Assertions.assertThat;

import fr.unify.shared.application.SessionRevocationPort;
import jakarta.servlet.FilterChain;
import java.time.Instant;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;

class SessionRevocationFilterTest {

  private static final Instant REVOKED_AT = Instant.parse("2026-12-23T12:00:00Z");

  @AfterEach
  void clearSecurityContext() {
    SecurityContextHolder.clearContext();
  }

  @Test
  void letsUnauthenticatedRequestThrough() throws Exception {
    MockHttpServletResponse response = run(filter(subject -> {}), null);

    assertThat(response.getStatus()).isEqualTo(200);
  }

  @Test
  void letsRequestWithNonJwtPrincipalThrough() throws Exception {
    SecurityContextHolder.getContext()
        .setAuthentication(
            new UsernamePasswordAuthenticationToken("service", null, java.util.List.of()));

    MockHttpServletResponse response = run(filter(subject -> {}), null);

    assertThat(response.getStatus()).isEqualTo(200);
  }

  @Test
  void rejectsTokenIssuedBeforeRevocation() throws Exception {
    SessionRevocationPort revocations = new FixedRevocation(REVOKED_AT);
    authenticate(jwt("subject-alice", REVOKED_AT.minusSeconds(1)));

    MockHttpServletResponse response = run(new SessionRevocationFilter(revocations), null);

    assertThat(response.getStatus()).isEqualTo(401);
    assertThat(response.getHeader(HttpHeaders.WWW_AUTHENTICATE)).contains("invalid_token");
    assertThat(response.getContentType()).startsWith(MediaType.APPLICATION_JSON_VALUE);
    assertThat(response.getContentAsString())
        .contains("\"code\":\"UNAUTHENTICATED\"")
        .contains(SessionRevocationFilter.SESSION_REVOKED_MESSAGE);
    assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
  }

  @Test
  void rejectsTokenIssuedAtOrInSameSecondAsRevocation() throws Exception {
    authenticate(jwt("subject-alice", REVOKED_AT));

    MockHttpServletResponse response =
        run(new SessionRevocationFilter(new FixedRevocation(REVOKED_AT)), null);

    assertThat(response.getStatus()).isEqualTo(401);
  }

  @Test
  void rejectsTokenIssuedInSameSecondWhenRevocationHasSubseconds() throws Exception {
    Instant revocation = Instant.parse("2026-12-23T12:00:00.500Z");
    authenticate(jwt("subject-alice", Instant.parse("2026-12-23T12:00:00Z")));

    MockHttpServletResponse response =
        run(new SessionRevocationFilter(new FixedRevocation(revocation)), null);

    assertThat(response.getStatus()).isEqualTo(401);
  }

  @Test
  void acceptsTokenIssuedAfterRevocation() throws Exception {
    authenticate(jwt("subject-alice", REVOKED_AT.plusSeconds(1)));

    MockHttpServletResponse response =
        run(new SessionRevocationFilter(new FixedRevocation(REVOKED_AT)), null);

    assertThat(response.getStatus()).isEqualTo(200);
  }

  @Test
  void acceptsTokenWhenSubjectWasNeverRevoked() throws Exception {
    authenticate(jwt("subject-bob", REVOKED_AT.minusSeconds(1)));

    MockHttpServletResponse response =
        run(new SessionRevocationFilter(new FixedRevocation(REVOKED_AT)), null);

    assertThat(response.getStatus()).isEqualTo(200);
  }

  @Test
  void ignoresJwtWithoutSubjectOrIssuedAt() throws Exception {
    authenticate(
        Jwt.withTokenValue("token").header("alg", "none").claim("scope", "openid").build());

    MockHttpServletResponse response =
        run(new SessionRevocationFilter(new FixedRevocation(REVOKED_AT)), null);

    assertThat(response.getStatus()).isEqualTo(200);
  }

  private SessionRevocationFilter filter(SessionRevocationPort port) {
    return new SessionRevocationFilter(port);
  }

  private MockHttpServletResponse run(
      SessionRevocationFilter filter, MockHttpServletRequest request) throws Exception {
    MockHttpServletRequest effectiveRequest =
        request == null ? new MockHttpServletRequest() : request;
    MockHttpServletResponse response = new MockHttpServletResponse();
    AtomicBoolean continued = new AtomicBoolean();
    FilterChain chain = (req, res) -> continued.set(true);
    filter.doFilter(effectiveRequest, response, chain);
    if (!continued.get()) {
      return response;
    }
    response.setStatus(200);
    return response;
  }

  private static void authenticate(Jwt jwt) {
    SecurityContextHolder.getContext()
        .setAuthentication(
            UsernamePasswordAuthenticationToken.authenticated(jwt, null, java.util.List.of()));
  }

  private static Jwt jwt(String subject, Instant issuedAt) {
    Jwt.Builder builder = Jwt.withTokenValue("token").header("alg", "none").subject(subject);
    if (issuedAt != null) {
      builder.issuedAt(issuedAt);
    }
    return builder.build();
  }

  private record FixedRevocation(Instant revokedAt) implements SessionRevocationPort {
    @Override
    public void revoke(String subject) {}

    @Override
    public Optional<Instant> revokedAt(String subject) {
      return "subject-alice".equals(subject) ? Optional.of(revokedAt) : Optional.empty();
    }
  }
}
