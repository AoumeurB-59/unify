package fr.unify.identity.infrastructure.rest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import fr.unify.identity.application.AuditEvent;
import fr.unify.identity.application.AuditLogRecorder;
import fr.unify.identity.application.CancelEmailChangeUseCase;
import fr.unify.identity.application.EmailChangeRequestRepository;
import fr.unify.identity.application.FakePermissionMatrixRepository;
import fr.unify.identity.application.FakeProfileRepository;
import fr.unify.identity.application.GetMyProfileUseCase;
import fr.unify.identity.application.PendingEmailChange;
import fr.unify.identity.application.PendingEmailChangeLookup;
import fr.unify.identity.application.PersonEmailAlreadyExistsException;
import fr.unify.identity.application.PersonProfileAnonymizedException;
import fr.unify.identity.application.PersonProfileFieldError;
import fr.unify.identity.application.PersonProfileUpdateResult;
import fr.unify.identity.application.PersonProfileValidationException;
import fr.unify.identity.application.PersonSummary;
import fr.unify.identity.application.RequestEmailChange;
import fr.unify.identity.application.RequestEmailChangeUseCase;
import fr.unify.identity.application.UpdateMyPersonUseCase;
import fr.unify.identity.application.UserAccountRepository;
import fr.unify.identity.domain.AccountStatus;
import fr.unify.identity.domain.AuditEntry;
import fr.unify.identity.domain.EmailChangeRequest;
import fr.unify.identity.domain.EmailChangeRequestFieldError;
import fr.unify.identity.domain.EmailChangeRequestValidationException;
import fr.unify.identity.domain.InvitationStatus;
import fr.unify.identity.domain.Profile;
import fr.unify.identity.domain.UserAccount;
import fr.unify.shared.infrastructure.rest.ApiExceptionHandler;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.client.EntityExchangeResult;
import org.springframework.test.web.servlet.client.RestTestClient;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

class MyProfileControllerTest {

  private static final UUID PERSON_ID = UUID.fromString("00000000-0000-0000-0000-000000000050");
  private static final LocalDate BIRTH_DATE = LocalDate.of(1990, 5, 12);
  private static final Instant NOW = Instant.parse("2026-12-26T10:00:00Z");
  private static final PersonSummary PERSON =
      new PersonSummary(
          PERSON_ID,
          "Dupont",
          "Marie",
          BIRTH_DATE,
          "marie.dupont@example.test",
          "+33 6 12 34 56 78");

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
  void returnsIdentityEmailAndProfilesOfAuthenticatedAccount() {
    RestTestClient client =
        clientFor(
            Optional.of("subject-marie"),
            Map.of(
                "subject-marie",
                UserAccount.create(
                    PERSON_ID,
                    "subject-marie",
                    Set.of(Profile.ADMINISTRATEUR, Profile.INTERVENANT))));

    EntityExchangeResult<String> response =
        client
            .get()
            .uri("/api/v1/me")
            .exchange()
            .expectStatus()
            .isOk()
            .expectBody(String.class)
            .returnResult();

    JsonNode body = body(response);
    assertThat(body.path("personId").asString()).isEqualTo(PERSON_ID.toString());
    assertThat(body.path("lastName").asString()).isEqualTo("Dupont");
    assertThat(body.path("firstName").asString()).isEqualTo("Marie");
    assertThat(body.path("birthDate").asString()).isEqualTo("1990-05-12");
    assertThat(body.path("email").asString()).isEqualTo("marie.dupont@example.test");
    assertThat(body.path("phone").asString()).isEqualTo("+33 6 12 34 56 78");
    assertThat(body.path("profiles").toString())
        .isEqualTo("[\"ADMINISTRATEUR\",\"INTERVENANT\",\"ELEVE_ADHERENT\"]");
  }

  @Test
  void mapsMissingAccountToAccountNotFoundCode() {
    RestTestClient client = clientFor(Optional.of("subject-inconnu"), Map.of());

    EntityExchangeResult<String> response =
        client
            .get()
            .uri("/api/v1/me")
            .exchange()
            .expectStatus()
            .isNotFound()
            .expectBody(String.class)
            .returnResult();

    assertThat(body(response).path("code").asString()).isEqualTo("ACCOUNT_NOT_FOUND");
  }

  @Test
  void mapsDisabledAccountToAccessDeniedCode() {
    UserAccount disabled =
        UserAccount.reconstitute(
            UUID.randomUUID(),
            PERSON_ID,
            "subject-disabled",
            AccountStatus.DISABLED,
            InvitationStatus.ACCEPTED,
            Instant.parse("2026-01-15T10:15:30Z"),
            Set.of(Profile.ELEVE_ADHERENT));
    RestTestClient client =
        clientFor(Optional.of("subject-disabled"), Map.of("subject-disabled", disabled));

    EntityExchangeResult<String> response =
        client
            .get()
            .uri("/api/v1/me")
            .exchange()
            .expectStatus()
            .isForbidden()
            .expectBody(String.class)
            .returnResult();

    assertThat(body(response).path("code").asString()).isEqualTo("ACCESS_DENIED");
  }

  @Test
  void updatesMyPersonAndMapsUpdatedProfile() {
    RestTestClient client =
        clientFor(
            Optional.of("subject-marie"),
            Map.of(
                "subject-marie",
                UserAccount.create(PERSON_ID, "subject-marie", Set.of(Profile.INTERVENANT))),
            (personId, update) -> {
              assertThat(update)
                  .isEqualTo(
                      new fr.unify.identity.application.PersonProfileUpdate(
                          " Martin ", "Claire", BIRTH_DATE, null));
              return new PersonProfileUpdateResult(
                  new PersonSummary(
                      personId, "Martin", "Claire", BIRTH_DATE, "marie.dupont@example.test", null),
                  List.of("lastName", "firstName", "phone"));
            });

    EntityExchangeResult<String> response =
        client
            .put()
            .uri("/api/v1/me/person")
            .contentType(MediaType.APPLICATION_JSON)
            .body(
                """
                {"lastName":" Martin ","firstName":"Claire","birthDate":"1990-05-12","phone":null}
                """)
            .exchange()
            .expectStatus()
            .isOk()
            .expectBody(String.class)
            .returnResult();

    JsonNode body = body(response);
    assertThat(body.path("lastName").asString()).isEqualTo("Martin");
    assertThat(body.path("firstName").asString()).isEqualTo("Claire");
    assertThat(body.path("phone").isNull()).isTrue();
    assertThat(body.path("profiles").toString()).isEqualTo("[\"INTERVENANT\",\"ELEVE_ADHERENT\"]");
  }

  @Test
  void mapsUpdateValidationErrorsToValidationErrorCode() {
    RestTestClient client =
        clientFor(
            Optional.of("subject-marie"),
            Map.of(
                "subject-marie",
                UserAccount.create(PERSON_ID, "subject-marie", Set.of(Profile.INTERVENANT))),
            (personId, update) -> {
              throw new PersonProfileValidationException(
                  List.of(new PersonProfileFieldError("lastName", "REQUIRED")));
            });

    EntityExchangeResult<String> response =
        client
            .put()
            .uri("/api/v1/me/person")
            .contentType(MediaType.APPLICATION_JSON)
            .body(
                """
                {"lastName":"","firstName":"Claire","birthDate":"1990-05-12","phone":null}
                """)
            .exchange()
            .expectStatus()
            .isBadRequest()
            .expectBody(String.class)
            .returnResult();

    JsonNode body = body(response);
    assertThat(body.path("code").asString()).isEqualTo("VALIDATION_ERROR");
    assertThat(body.path("details").get(0).path("field").asString()).isEqualTo("lastName");
    assertThat(body.path("details").get(0).path("code").asString()).isEqualTo("REQUIRED");
  }

  @Test
  void mapsAnonymizedRefusalToPersonAnonymizedCode() {
    RestTestClient client =
        clientFor(
            Optional.of("subject-marie"),
            Map.of(
                "subject-marie",
                UserAccount.create(PERSON_ID, "subject-marie", Set.of(Profile.INTERVENANT))),
            (personId, update) -> {
              throw new PersonProfileAnonymizedException();
            });

    EntityExchangeResult<String> response =
        client
            .put()
            .uri("/api/v1/me/person")
            .contentType(MediaType.APPLICATION_JSON)
            .body(
                """
                {"lastName":"Martin","firstName":"Claire","birthDate":"1990-05-12","phone":null}
                """)
            .exchange()
            .expectStatus()
            .isEqualTo(409)
            .expectBody(String.class)
            .returnResult();

    assertThat(body(response).path("code").asString()).isEqualTo("PERSON_ANONYMIZED");
  }

  @Test
  void requestsEmailChangeAndReturnsPendingStateOrNoContent() {
    RequestEmailChangeUseCase request = mock(RequestEmailChangeUseCase.class);
    CancelEmailChangeUseCase cancel = mock(CancelEmailChangeUseCase.class);
    RestTestClient client = emailClient(request, cancel);
    Instant expiresAt = NOW.plusSeconds(24 * 3600);
    when(request.request(new RequestEmailChange("nouvelle@example.test", "ar")))
        .thenReturn(Optional.of(new PendingEmailChange("nouvelle@example.test", expiresAt)));

    EntityExchangeResult<String> accepted =
        client
            .put()
            .uri("/api/v1/me/email")
            .contentType(MediaType.APPLICATION_JSON)
            .body("{\"email\":\"nouvelle@example.test\",\"language\":\"ar\"}")
            .exchange()
            .expectStatus()
            .isAccepted()
            .expectBody(String.class)
            .returnResult();

    JsonNode body = body(accepted);
    assertThat(body.path("pendingEmail").asString()).isEqualTo("nouvelle@example.test");
    assertThat(body.path("pendingEmailExpiresAt").asString()).isEqualTo(expiresAt.toString());

    when(request.request(new RequestEmailChange("marie.dupont@example.test", null)))
        .thenReturn(Optional.empty());
    client
        .put()
        .uri("/api/v1/me/email")
        .contentType(MediaType.APPLICATION_JSON)
        .body("{\"email\":\"marie.dupont@example.test\"}")
        .exchange()
        .expectStatus()
        .isNoContent();
  }

  @Test
  void cancelsEmailChangeWithNoContent() {
    RequestEmailChangeUseCase request = mock(RequestEmailChangeUseCase.class);
    CancelEmailChangeUseCase cancel = mock(CancelEmailChangeUseCase.class);
    RestTestClient client = emailClient(request, cancel);

    client.delete().uri("/api/v1/me/email").exchange().expectStatus().isNoContent();

    verify(cancel).cancel();
  }

  @Test
  void mapsEmailChangeValidationAndConflictErrors() {
    RequestEmailChangeUseCase request = mock(RequestEmailChangeUseCase.class);
    CancelEmailChangeUseCase cancel = mock(CancelEmailChangeUseCase.class);
    RestTestClient client = emailClient(request, cancel);
    when(request.request(new RequestEmailChange("", "de")))
        .thenThrow(
            new EmailChangeRequestValidationException(
                List.of(
                    new EmailChangeRequestFieldError("email", "REQUIRED"),
                    new EmailChangeRequestFieldError("language", "INVALID_LANGUAGE"))));

    EntityExchangeResult<String> validation =
        client
            .put()
            .uri("/api/v1/me/email")
            .contentType(MediaType.APPLICATION_JSON)
            .body("{\"email\":\"\",\"language\":\"de\"}")
            .exchange()
            .expectStatus()
            .isBadRequest()
            .expectBody(String.class)
            .returnResult();
    JsonNode error = body(validation);
    assertThat(error.path("code").asString()).isEqualTo("VALIDATION_ERROR");
    assertThat(error.path("details").get(0).path("field").asString()).isEqualTo("email");
    assertThat(error.path("details").get(0).path("code").asString()).isEqualTo("REQUIRED");
    assertThat(error.path("details").get(1).path("field").asString()).isEqualTo("language");
    assertThat(error.path("details").get(1).path("code").asString()).isEqualTo("INVALID_LANGUAGE");

    when(request.request(new RequestEmailChange("prise@example.test", null)))
        .thenThrow(new PersonEmailAlreadyExistsException());
    EntityExchangeResult<String> conflict =
        client
            .put()
            .uri("/api/v1/me/email")
            .contentType(MediaType.APPLICATION_JSON)
            .body("{\"email\":\"prise@example.test\"}")
            .exchange()
            .expectStatus()
            .isEqualTo(409)
            .expectBody(String.class)
            .returnResult();
    assertThat(body(conflict).path("code").asString()).isEqualTo("PERSON_EMAIL_ALREADY_EXISTS");
  }

  private RestTestClient clientFor(
      Optional<String> subject, Map<String, UserAccount> accountsBySubject) {
    return clientFor(
        subject,
        accountsBySubject,
        (personId, update) -> new PersonProfileUpdateResult(PERSON, List.of()));
  }

  private RestTestClient clientFor(
      Optional<String> subject,
      Map<String, UserAccount> accountsBySubject,
      fr.unify.identity.application.PersonProfileUpdatePort personProfileUpdatePort) {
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
            return accountsBySubject.values().stream()
                .anyMatch(
                    account -> account.id().equals(accountId) && account.isInvitationPending());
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
    EmailChangeRequestRepository emailChanges =
        new EmailChangeRequestRepository() {
          @Override
          public EmailChangeRequest save(EmailChangeRequest request) {
            return request;
          }

          @Override
          public Optional<EmailChangeRequest> findByPersonId(UUID personId) {
            return Optional.empty();
          }

          @Override
          public Optional<EmailChangeRequest> findByNewEmail(String newEmail) {
            return Optional.empty();
          }

          @Override
          public Optional<EmailChangeRequest> findByTokenHashForUpdate(String tokenHash) {
            return Optional.empty();
          }

          @Override
          public void deleteByPersonId(UUID personId) {}

          @Override
          public int deleteExpired(Instant now) {
            return 0;
          }
        };
    PendingEmailChangeLookup pendingEmailChanges =
        new PendingEmailChangeLookup(emailChanges, Clock.fixed(NOW, ZoneOffset.UTC));
    FakeProfileRepository profileRepository = FakeProfileRepository.withBuiltIns();
    FakePermissionMatrixRepository permissionMatrix = new FakePermissionMatrixRepository();
    GetMyProfileUseCase getUseCase =
        new GetMyProfileUseCase(
            () -> subject,
            accounts,
            profileRepository,
            permissionMatrix,
            personId -> PERSON_ID.equals(personId) ? Optional.of(PERSON) : Optional.empty(),
            NO_OP_RECORDER,
            new fr.unify.identity.application.AcceptPendingInvitationUseCase(
                accounts, NO_OP_RECORDER),
            pendingEmailChanges);
    UpdateMyPersonUseCase updateUseCase =
        new UpdateMyPersonUseCase(
            () -> subject,
            accounts,
            profileRepository,
            permissionMatrix,
            personProfileUpdatePort,
            NO_OP_RECORDER,
            new fr.unify.identity.application.AcceptPendingInvitationUseCase(
                accounts, NO_OP_RECORDER),
            pendingEmailChanges);
    return controllerClient(
        getUseCase,
        updateUseCase,
        mock(RequestEmailChangeUseCase.class),
        mock(CancelEmailChangeUseCase.class));
  }

  private static RestTestClient emailClient(
      RequestEmailChangeUseCase requestEmail, CancelEmailChangeUseCase cancelEmail) {
    return controllerClient(
        mock(GetMyProfileUseCase.class),
        mock(UpdateMyPersonUseCase.class),
        requestEmail,
        cancelEmail);
  }

  private static RestTestClient controllerClient(
      GetMyProfileUseCase getMyProfile,
      UpdateMyPersonUseCase updateMyPerson,
      RequestEmailChangeUseCase requestEmail,
      CancelEmailChangeUseCase cancelEmail) {
    return RestTestClient.bindToController(
            new MyProfileController(getMyProfile, updateMyPerson, requestEmail, cancelEmail))
        .configureServer(builder ->
            builder.setControllerAdvice(new IdentityExceptionHandler(), new ApiExceptionHandler()))
        .build();
  }

  private JsonNode body(EntityExchangeResult<String> response) {
    return json.readTree(response.getResponseBody());
  }
}
