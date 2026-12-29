package fr.unify.identity.infrastructure.rest;

import static org.assertj.core.api.Assertions.assertThat;

import fr.unify.identity.application.AcceptPendingInvitationUseCase;
import fr.unify.identity.application.AuditEvent;
import fr.unify.identity.application.AuditLogQuery;
import fr.unify.identity.application.AuditLogRecorder;
import fr.unify.identity.application.AuditLogRepository;
import fr.unify.identity.application.AuditPageResult;
import fr.unify.identity.application.ListMyLoginHistoryUseCase;
import fr.unify.identity.application.UserAccountRepository;
import fr.unify.identity.domain.AccountStatus;
import fr.unify.identity.domain.AuditEntry;
import fr.unify.identity.domain.AuditEventType;
import fr.unify.identity.domain.InvitationStatus;
import fr.unify.identity.domain.Profile;
import fr.unify.identity.domain.UserAccount;
import fr.unify.shared.infrastructure.rest.ApiExceptionHandler;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.client.EntityExchangeResult;
import org.springframework.test.web.servlet.client.RestTestClient;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

class LoginHistoryControllerTest {

  private static final UUID PERSON_ID = UUID.fromString("00000000-0000-0000-0000-000000000130");
  private static final AuditLogRecorder NO_OP_RECORDER =
      new AuditLogRecorder() {
        @Override
        public AuditEntry record(AuditEvent event) {
          return null;
        }

        @Override
        public AuditEntry recordAccessDenied(AuditEvent event) {
          return null;
        }
      };

  private final JsonMapper json = JsonMapper.builder().build();

  @Test
  void returnsOwnLoginHistoryPage() {
    AuditEntry entry =
        AuditEntry.create(
            UUID.fromString("00000000-0000-0000-0000-000000000131"),
            Instant.parse("2026-12-22T10:00:00Z"),
            "keycloak",
            AuditEventType.LOGIN_SUCCEEDED,
            "psn-" + PERSON_ID,
            "corr",
            Map.of("clientId", "unify-web"),
            null);
    RestTestClient client =
        clientFor(
            Optional.of("subject-alice"),
            Map.of("subject-alice", UserAccount.create(PERSON_ID, "subject-alice", Set.of())),
            pseudonym -> new AuditPageResult(List.of(entry), 0, 20, 1, 1));

    EntityExchangeResult<String> response =
        client
            .get()
            .uri("/api/v1/me/login-history")
            .exchange()
            .expectStatus()
            .isOk()
            .expectBody(String.class)
            .returnResult();

    JsonNode body = json.readTree(response.getResponseBody());
    assertThat(body.path("totalElements").asLong()).isEqualTo(1);
    assertThat(body.path("items").get(0).path("eventType").asString()).isEqualTo("LOGIN_SUCCEEDED");
    assertThat(body.path("items").get(0).path("details").path("clientId").asString())
        .isEqualTo("unify-web");
    assertThat(body.path("items").get(0).has("personPseudonym")).isFalse();
  }

  @Test
  void mapsMissingAccountToNotFoundAndDisabledAccountToForbidden() {
    RestTestClient missing =
        clientFor(Optional.of("subject-inconnu"), Map.of(), pseudonym -> emptyPage());
    missing.get().uri("/api/v1/me/login-history").exchange().expectStatus().isNotFound();

    UserAccount disabled =
        UserAccount.reconstitute(
            UUID.randomUUID(),
            PERSON_ID,
            "subject-disabled",
            AccountStatus.DISABLED,
            InvitationStatus.ACCEPTED,
            Instant.parse("2026-01-15T10:15:30Z"),
            Set.of(Profile.ELEVE_ADHERENT));
    RestTestClient forbidden =
        clientFor(
            Optional.of("subject-disabled"),
            Map.of("subject-disabled", disabled),
            pseudonym -> emptyPage());
    forbidden.get().uri("/api/v1/me/login-history").exchange().expectStatus().isForbidden();
  }

  @Test
  void mapsInvalidPaginationToValidationError() {
    RestTestClient client =
        clientFor(
            Optional.of("subject-alice"),
            Map.of("subject-alice", UserAccount.create(PERSON_ID, "subject-alice", Set.of())),
            pseudonym -> emptyPage());

    EntityExchangeResult<String> response =
        client
            .get()
            .uri("/api/v1/me/login-history?page=-1&size=0")
            .exchange()
            .expectStatus()
            .isBadRequest()
            .expectBody(String.class)
            .returnResult();

    assertThat(json.readTree(response.getResponseBody()).path("code").asString())
        .isEqualTo("VALIDATION_ERROR");
  }

  private static AuditPageResult emptyPage() {
    return new AuditPageResult(List.of(), 0, 20, 0, 0);
  }

  private RestTestClient clientFor(
      Optional<String> subject,
      Map<String, UserAccount> accountsBySubject,
      java.util.function.Function<String, AuditPageResult> search) {
    UserAccountRepository accounts =
        new UserAccountRepository() {
          @Override
          public UserAccount save(UserAccount account) {
            return account;
          }

          @Override
          public void delete(UserAccount account) {}

          @Override
          public Optional<UserAccount> findBySubject(String candidate) {
            return Optional.ofNullable(accountsBySubject.get(candidate));
          }

          @Override
          public Optional<UserAccount> findByPersonId(UUID personId) {
            return accountsBySubject.values().stream()
                .filter(account -> account.personId().equals(personId))
                .findFirst();
          }

          @Override
          public boolean markInvitationAccepted(UUID accountId) {
            return true;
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
    AuditLogRepository repository =
        new AuditLogRepository() {
          @Override
          public void lockForAppend() {}

          @Override
          public Optional<AuditEntry> findLast() {
            return Optional.empty();
          }

          @Override
          public AuditEntry append(AuditEntry entry) {
            return entry;
          }

          @Override
          public AuditPageResult search(AuditLogQuery query) {
            return emptyPage();
          }

          @Override
          public AuditPageResult searchAuthenticationEvents(
              String personPseudonym, int page, int size) {
            return search.apply(personPseudonym);
          }

          @Override
          public List<AuditEntry> findAllOrderedBySequence() {
            return List.of();
          }
        };
    AcceptPendingInvitationUseCase acceptInvitation =
        new AcceptPendingInvitationUseCase(accounts, NO_OP_RECORDER);
    ListMyLoginHistoryUseCase useCase =
        new ListMyLoginHistoryUseCase(
            () -> subject,
            accounts,
            personId -> "psn-" + personId,
            repository,
            NO_OP_RECORDER,
            acceptInvitation);
    return RestTestClient.bindToController(new LoginHistoryController(useCase))
        .configureServer(builder ->
            builder.setControllerAdvice(
                new IdentityExceptionHandler(),
                new AuditExceptionHandler(),
                new ApiExceptionHandler()))
        .build();
  }
}
