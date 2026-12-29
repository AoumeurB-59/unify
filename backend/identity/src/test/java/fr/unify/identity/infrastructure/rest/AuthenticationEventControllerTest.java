package fr.unify.identity.infrastructure.rest;

import static org.assertj.core.api.Assertions.assertThat;

import fr.unify.identity.application.AuditEvent;
import fr.unify.identity.application.AuditLogRecorder;
import fr.unify.identity.application.RecordAuthenticationEventUseCase;
import fr.unify.identity.application.UserAccountRepository;
import fr.unify.identity.domain.AuditEntry;
import fr.unify.identity.domain.AuditEventType;
import fr.unify.identity.domain.UserAccount;
import fr.unify.shared.infrastructure.rest.ApiExceptionHandler;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.client.EntityExchangeResult;
import org.springframework.test.web.servlet.client.RestTestClient;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

class AuthenticationEventControllerTest {

  private static final UUID PERSON_ID = UUID.fromString("00000000-0000-0000-0000-000000000140");
  private final List<AuditEvent> recorded = new ArrayList<>();
  private final JsonMapper json = JsonMapper.builder().build();

  private RestTestClient client() {
    UserAccountRepository accounts =
        new UserAccountRepository() {
          @Override
          public UserAccount save(UserAccount account) {
            return account;
          }

          @Override
          public void delete(UserAccount account) {}

          @Override
          public Optional<UserAccount> findBySubject(String subject) {
            return "subject-alice".equals(subject)
                ? Optional.of(UserAccount.create(PERSON_ID, subject, Set.of()))
                : Optional.empty();
          }

          @Override
          public Optional<UserAccount> findByPersonId(UUID personId) {
            return Optional.empty();
          }

          @Override
          public boolean markInvitationAccepted(UUID accountId) {
            return false;
          }

          @Override
          public boolean existsByPersonId(UUID personId) {
            return false;
          }

          @Override
          public java.util.Map<String, Long> countAccountsByProfile() {
            return java.util.Map.of();
          }

          @Override
          public Optional<UserAccount> findAnyByProfile(String profile) {
            return Optional.empty();
          }
        };
    AuditLogRecorder recorder =
        new AuditLogRecorder() {
          @Override
          public AuditEntry record(AuditEvent event) {
            recorded.add(event);
            return AuditEntry.create(
                UUID.randomUUID(),
                event.occurredAt() == null ? Instant.EPOCH : event.occurredAt(),
                event.actor(),
                event.eventType(),
                null,
                "corr",
                event.details(),
                null);
          }

          @Override
          public AuditEntry recordAccessDenied(AuditEvent event) {
            return record(event);
          }
        };
    RecordAuthenticationEventUseCase useCase =
        new RecordAuthenticationEventUseCase(accounts, recorder);
    return RestTestClient.bindToController(new AuthenticationEventController(useCase))
        .configureServer(builder ->
            builder.setControllerAdvice(
                new IdentityExceptionHandler(),
                new AuditExceptionHandler(),
                new ApiExceptionHandler()))
        .build();
  }

  @Test
  void recordsValidAuthenticationEventAndReturnsAccepted() {
    EntityExchangeResult<String> response =
        client()
            .post()
            .uri("/api/v1/internal/auth-events")
            .contentType(MediaType.APPLICATION_JSON)
            .body(
                """
                {"eventId":"evt-1","eventType":"LOGIN_SUCCEEDED","subject":"subject-alice",
                 "occurredAt":"2026-12-22T10:00:00Z","details":{"clientId":"unify-web"}}
                """)
            .exchange()
            .expectStatus()
            .isAccepted()
            .expectBody(String.class)
            .returnResult();

    assertThat(response.getStatus().value()).isEqualTo(202);
    assertThat(recorded)
        .singleElement()
        .satisfies(event -> {
          assertThat(event.eventType()).isEqualTo(AuditEventType.LOGIN_SUCCEEDED);
          assertThat(event.personId()).isEqualTo(PERSON_ID);
          assertThat(event.details())
              .containsEntry("eventId", "evt-1")
              .containsEntry("clientId", "unify-web");
        });
  }

  @Test
  void rejectsNonAuthenticationEventTypeAndMalformedBody() {
    EntityExchangeResult<String> nonAuth =
        client()
            .post()
            .uri("/api/v1/internal/auth-events")
            .contentType(MediaType.APPLICATION_JSON)
            .body("{\"eventType\":\"ACCESS_DENIED\",\"subject\":\"subject-alice\"}")
            .exchange()
            .expectStatus()
            .isBadRequest()
            .expectBody(String.class)
            .returnResult();
    JsonNode body = json.readTree(nonAuth.getResponseBody());
    assertThat(body.path("code").asString()).isEqualTo("VALIDATION_ERROR");
    assertThat(body.path("details").get(0).path("field").asString()).isEqualTo("eventType");

    client()
        .post()
        .uri("/api/v1/internal/auth-events")
        .contentType(MediaType.APPLICATION_JSON)
        .body("{")
        .exchange()
        .expectStatus()
        .isBadRequest();
  }
}
