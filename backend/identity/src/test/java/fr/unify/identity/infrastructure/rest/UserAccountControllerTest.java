package fr.unify.identity.infrastructure.rest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import fr.unify.identity.application.AssignProfileUseCase;
import fr.unify.identity.application.AuditEvent;
import fr.unify.identity.application.AuditLogRecorder;
import fr.unify.identity.application.DeactivateAccountUseCase;
import fr.unify.identity.application.DeleteUserAccountUseCase;
import fr.unify.identity.application.EmailChangeRequestRepository;
import fr.unify.identity.application.FakeProfileRepository;
import fr.unify.identity.application.GetUserAccountUseCase;
import fr.unify.identity.application.IdentityProviderException;
import fr.unify.identity.application.IdentityProviderPort;
import fr.unify.identity.application.IdentityProviderUser;
import fr.unify.identity.application.InviteUserAccountUseCase;
import fr.unify.identity.application.PersonSummary;
import fr.unify.identity.application.ReactivateAccountUseCase;
import fr.unify.identity.application.RemoveProfileUseCase;
import fr.unify.identity.application.ResendInvitationUseCase;
import fr.unify.identity.application.RevokeAccountSessionsUseCase;
import fr.unify.identity.application.UserAccountRepository;
import fr.unify.identity.domain.AccountStatus;
import fr.unify.identity.domain.AuditEntry;
import fr.unify.identity.domain.AuditEventType;
import fr.unify.identity.domain.InvitationStatus;
import fr.unify.identity.domain.Profile;
import fr.unify.identity.domain.UserAccount;
import fr.unify.shared.application.AccessDeniedException;
import fr.unify.shared.application.AuthorizationPort;
import fr.unify.shared.infrastructure.rest.ApiExceptionHandler;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.client.EntityExchangeResult;
import org.springframework.test.web.servlet.client.RestTestClient;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

class UserAccountControllerTest {

  private static final UUID PERSON_ID = UUID.fromString("00000000-0000-0000-0000-000000000100");
  private static final UUID OTHER_PERSON_ID =
      UUID.fromString("00000000-0000-0000-0000-000000000101");
  private static final String ADMIN_SUBJECT = "subject-admin";
  private static final LocalDate BIRTH_DATE = LocalDate.of(1990, 5, 12);
  private static final PersonSummary PERSON =
      new PersonSummary(PERSON_ID, "Dupont", "Marie", BIRTH_DATE, "marie.dupont@example.test");

  private final JsonMapper json = JsonMapper.builder().build();
  private final Map<UUID, UserAccount> stored = new LinkedHashMap<>();
  private final Map<UUID, PersonSummary> persons = new LinkedHashMap<>();
  private final List<AuditEvent> auditEvents = new ArrayList<>();
  private final List<String> activationSubjects = new ArrayList<>();
  private final List<String> revokedSubjects = new ArrayList<>();
  private final List<String> disabledSubjects = new ArrayList<>();
  private final List<String> enabledSubjects = new ArrayList<>();
  private final List<String> deletedSubjects = new ArrayList<>();
  private boolean deny;
  private boolean keycloakUnavailable;
  private RestTestClient client;

  @BeforeEach
  void setUp() {
    persons.put(PERSON_ID, PERSON);
    UserAccountRepository accounts =
        new UserAccountRepository() {
          @Override
          public UserAccount save(UserAccount account) {
            stored.put(account.id(), account);
            return account;
          }

          @Override
          public void delete(UserAccount account) {
            stored.remove(account.id());
          }

          @Override
          public Optional<UserAccount> findBySubject(String subject) {
            return stored.values().stream()
                .filter(account -> account.subject().equals(subject))
                .findFirst();
          }

          @Override
          public Optional<UserAccount> findByPersonId(UUID personId) {
            return stored.values().stream()
                .filter(account -> account.personId().equals(personId))
                .findFirst();
          }

          @Override
          public boolean markInvitationAccepted(UUID accountId) {
            UserAccount account = stored.get(accountId);
            if (account == null || !account.isInvitationPending()) {
              return false;
            }
            stored.put(accountId, account.acceptInvitation());
            return true;
          }

          @Override
          public boolean existsByPersonId(UUID personId) {
            return stored.values().stream().anyMatch(a -> a.personId().equals(personId));
          }

          @Override
          public java.util.Map<String, Long> countAccountsByProfile() {
            return java.util.Map.of();
          }

          @Override
          public Optional<UserAccount> findAnyByProfile(String profile) {
            return stored.values().stream().filter(a -> a.hasProfile(profile)).findFirst();
          }
        };
    IdentityProviderPort identityProvider =
        new IdentityProviderPort() {
          @Override
          public void revokeSessions(String subject) {
            if (keycloakUnavailable) {
              throw new IdentityProviderException("API Admin Keycloak indisponible (HTTP 503)");
            }
            revokedSubjects.add(subject);
          }

          @Override
          public void disableUser(String subject) {
            if (keycloakUnavailable) {
              throw new IdentityProviderException("API Admin Keycloak indisponible (HTTP 503)");
            }
            disabledSubjects.add(subject);
          }

          @Override
          public void enableUser(String subject) {
            if (keycloakUnavailable) {
              throw new IdentityProviderException("API Admin Keycloak indisponible (HTTP 503)");
            }
            enabledSubjects.add(subject);
          }

          @Override
          public void deleteUser(String subject) {
            if (keycloakUnavailable) {
              throw new IdentityProviderException("API Admin Keycloak indisponible (HTTP 503)");
            }
            deletedSubjects.add(subject);
          }

          @Override
          public void anonymizeUser(String subject, IdentityProviderUser anonymousIdentity) {
            if (keycloakUnavailable) {
              throw new IdentityProviderException("API Admin Keycloak indisponible (HTTP 503)");
            }
          }

          @Override
          public void requireMfa(String subject) {
            if (keycloakUnavailable) {
              throw new IdentityProviderException("API Admin Keycloak indisponible (HTTP 503)");
            }
          }

          @Override
          public Optional<String> findUserByEmail(String email) {
            return Optional.empty();
          }

          @Override
          public String createUser(IdentityProviderUser user) {
            if (keycloakUnavailable) {
              throw new IdentityProviderException("API Admin Keycloak indisponible (HTTP 503)");
            }
            return "subject-invite";
          }

          @Override
          public void sendActivationEmail(String subject) {
            if (keycloakUnavailable) {
              throw new IdentityProviderException("API Admin Keycloak indisponible (HTTP 503)");
            }
            activationSubjects.add(subject);
          }

          @Override
          public void updateLoginEmail(String subject, String email) {
            if (keycloakUnavailable) {
              throw new IdentityProviderException("API Admin Keycloak indisponible (HTTP 503)");
            }
          }
        };
    AuthorizationPort authorization =
        permission -> {
          if (deny) {
            throw new AccessDeniedException("refus");
          }
        };
    AuditLogRecorder auditLog =
        new AuditLogRecorder() {
          @Override
          public AuditEntry record(AuditEvent event) {
            auditEvents.add(event);
            return null;
          }

          @Override
          public AuditEntry recordAccessDenied(AuditEvent event) {
            auditEvents.add(event);
            return null;
          }
        };
    FakeProfileRepository profiles = FakeProfileRepository.withBuiltIns();
    InviteUserAccountUseCase invite =
        new InviteUserAccountUseCase(
            accounts,
            profiles,
            personId -> Optional.ofNullable(persons.get(personId)),
            identityProvider,
            authorization,
            () -> Optional.of(ADMIN_SUBJECT),
            auditLog);
    ResendInvitationUseCase resend =
        new ResendInvitationUseCase(
            accounts, identityProvider, authorization, () -> Optional.of(ADMIN_SUBJECT), auditLog);
    GetUserAccountUseCase get = new GetUserAccountUseCase(accounts, authorization);
    AssignProfileUseCase assignProfile =
        new AssignProfileUseCase(
            accounts,
            profiles,
            identityProvider,
            authorization,
            () -> Optional.of(ADMIN_SUBJECT),
            auditLog);
    RemoveProfileUseCase removeProfile =
        new RemoveProfileUseCase(
            accounts, profiles, authorization, () -> Optional.of(ADMIN_SUBJECT), auditLog);
    DeactivateAccountUseCase deactivateAccount =
        new DeactivateAccountUseCase(
            accounts, identityProvider, authorization, () -> Optional.of(ADMIN_SUBJECT), auditLog);
    ReactivateAccountUseCase reactivateAccount =
        new ReactivateAccountUseCase(
            accounts, identityProvider, authorization, () -> Optional.of(ADMIN_SUBJECT), auditLog);
    RevokeAccountSessionsUseCase revokeSessions =
        new RevokeAccountSessionsUseCase(
            accounts,
            identityProvider,
            authorization,
            () -> Optional.of(ADMIN_SUBJECT),
            auditLog,
            subject -> {});
    DeleteUserAccountUseCase deleteAccount =
        new DeleteUserAccountUseCase(
            accounts,
            identityProvider,
            mock(EmailChangeRequestRepository.class),
            authorization,
            () -> Optional.of(ADMIN_SUBJECT),
            auditLog);
    client =
        RestTestClient.bindToController(
                new UserAccountController(
                    invite,
                    resend,
                    get,
                    assignProfile,
                    removeProfile,
                    deactivateAccount,
                    reactivateAccount,
                    revokeSessions,
                    deleteAccount))
            .configureServer(builder ->
                builder.setControllerAdvice(
                    new IdentityExceptionHandler(), new ApiExceptionHandler()))
            .build();
  }

  @Test
  void invitesPersonAndReturnsCreatedAccount() {
    EntityExchangeResult<String> response =
        client
            .post()
            .uri("/api/v1/persons/{personId}/account", PERSON_ID)
            .contentType(MediaType.APPLICATION_JSON)
            .body("{\"profiles\":[\"INTERVENANT\"]}")
            .exchange()
            .expectStatus()
            .isCreated()
            .expectHeader()
            .location("/api/v1/persons/" + PERSON_ID + "/account")
            .expectBody(String.class)
            .returnResult();

    JsonNode body = json.readTree(response.getResponseBody());
    assertThat(body.path("personId").asString()).isEqualTo(PERSON_ID.toString());
    assertThat(body.path("status").asString()).isEqualTo("ACTIVE");
    assertThat(body.path("invitationStatus").asString()).isEqualTo("PENDING");
    assertThat(body.path("profiles").toString()).isEqualTo("[\"INTERVENANT\",\"ELEVE_ADHERENT\"]");
    assertThat(body.path("createdAt").isString()).isTrue();
    assertThat(activationSubjects).containsExactly("subject-invite");
  }

  @Test
  void mapsSubjectConflictToConflict() {
    UUID otherPersonId = UUID.fromString("00000000-0000-0000-0000-000000000102");
    persons.put(
        otherPersonId,
        new PersonSummary(
            otherPersonId, "Autre", "Personne", BIRTH_DATE, "autre.personne@example.test"));
    stored.put(
        UUID.randomUUID(),
        UserAccount.create(OTHER_PERSON_ID, "subject-invite", Set.of(Profile.INTERVENANT)));

    EntityExchangeResult<String> response =
        client
            .post()
            .uri("/api/v1/persons/{personId}/account", otherPersonId)
            .contentType(MediaType.APPLICATION_JSON)
            .body("{\"profiles\":[\"INTERVENANT\"]}")
            .exchange()
            .expectStatus()
            .isEqualTo(409)
            .expectBody(String.class)
            .returnResult();

    assertThat(json.readTree(response.getResponseBody()).path("code").asString())
        .isEqualTo("ACCOUNT_CONFLICT");
  }

  @Test
  void rejectsMissingProfilesFieldWithValidationError() {
    EntityExchangeResult<String> response =
        client
            .post()
            .uri("/api/v1/persons/{personId}/account", PERSON_ID)
            .contentType(MediaType.APPLICATION_JSON)
            .body("{}")
            .exchange()
            .expectStatus()
            .isBadRequest()
            .expectBody(String.class)
            .returnResult();

    JsonNode body = json.readTree(response.getResponseBody());
    assertThat(body.path("code").asString()).isEqualTo("VALIDATION_ERROR");
    assertThat(body.path("details").get(0).path("code").asString()).isEqualTo("REQUIRED");
  }

  @Test
  void rejectsEmptyProfileSelectionWithValidationError() {
    EntityExchangeResult<String> response =
        client
            .post()
            .uri("/api/v1/persons/{personId}/account", PERSON_ID)
            .contentType(MediaType.APPLICATION_JSON)
            .body("{\"profiles\":[]}")
            .exchange()
            .expectStatus()
            .isBadRequest()
            .expectBody(String.class)
            .returnResult();

    JsonNode body = json.readTree(response.getResponseBody());
    assertThat(body.path("code").asString()).isEqualTo("VALIDATION_ERROR");
    assertThat(body.path("details").get(0).path("field").asString()).isEqualTo("profiles");
    assertThat(body.path("details").get(0).path("code").asString()).isEqualTo("REQUIRED");
  }

  @Test
  void mapsMissingPersonToPersonNotFound() {
    EntityExchangeResult<String> response =
        client
            .post()
            .uri("/api/v1/persons/{personId}/account", OTHER_PERSON_ID)
            .contentType(MediaType.APPLICATION_JSON)
            .body("{\"profiles\":[\"INTERVENANT\"]}")
            .exchange()
            .expectStatus()
            .isNotFound()
            .expectBody(String.class)
            .returnResult();

    assertThat(json.readTree(response.getResponseBody()).path("code").asString())
        .isEqualTo("PERSON_NOT_FOUND");
  }

  @Test
  void mapsSecondInvitationToConflict() {
    client
        .post()
        .uri("/api/v1/persons/{personId}/account", PERSON_ID)
        .contentType(MediaType.APPLICATION_JSON)
        .body("{\"profiles\":[\"INTERVENANT\"]}")
        .exchange()
        .expectStatus()
        .isCreated();

    EntityExchangeResult<String> second =
        client
            .post()
            .uri("/api/v1/persons/{personId}/account", PERSON_ID)
            .contentType(MediaType.APPLICATION_JSON)
            .body("{\"profiles\":[\"INTERVENANT\"]}")
            .exchange()
            .expectStatus()
            .isEqualTo(409)
            .expectBody(String.class)
            .returnResult();

    assertThat(json.readTree(second.getResponseBody()).path("code").asString())
        .isEqualTo("ACCOUNT_ALREADY_EXISTS_FOR_PERSON");
  }

  @Test
  void mapsKeycloakOutageToServiceUnavailableWithoutPersistingAccount() {
    keycloakUnavailable = true;

    EntityExchangeResult<String> response =
        client
            .post()
            .uri("/api/v1/persons/{personId}/account", PERSON_ID)
            .contentType(MediaType.APPLICATION_JSON)
            .body("{\"profiles\":[\"INTERVENANT\"]}")
            .exchange()
            .expectStatus()
            .isEqualTo(503)
            .expectBody(String.class)
            .returnResult();

    JsonNode body = json.readTree(response.getResponseBody());
    assertThat(body.path("code").asString()).isEqualTo("IDENTITY_PROVIDER_UNAVAILABLE");
    assertThat(body.path("message").asString()).contains("indisponible");
    assertThat(stored).isEmpty();
  }

  @Test
  void mapsDeniedPermissionToForbidden() {
    deny = true;

    EntityExchangeResult<String> response =
        client
            .post()
            .uri("/api/v1/persons/{personId}/account", PERSON_ID)
            .contentType(MediaType.APPLICATION_JSON)
            .body("{\"profiles\":[\"INTERVENANT\"]}")
            .exchange()
            .expectStatus()
            .isForbidden()
            .expectBody(String.class)
            .returnResult();

    assertThat(json.readTree(response.getResponseBody()).path("code").asString())
        .isEqualTo("ACCESS_DENIED");
  }

  @Test
  void returnsAccountOfPersonAndMapsMissingAccount() {
    stored.put(
        UUID.randomUUID(),
        UserAccount.reconstitute(
            UUID.randomUUID(),
            PERSON_ID,
            "subject-invite",
            AccountStatus.ACTIVE,
            InvitationStatus.PENDING,
            Instant.parse("2026-12-21T10:15:30Z"),
            Set.of(Profile.INTERVENANT)));

    EntityExchangeResult<String> response =
        client
            .get()
            .uri("/api/v1/persons/{personId}/account", PERSON_ID)
            .exchange()
            .expectStatus()
            .isOk()
            .expectBody(String.class)
            .returnResult();
    assertThat(json.readTree(response.getResponseBody()).path("invitationStatus").asString())
        .isEqualTo("PENDING");

    EntityExchangeResult<String> missing =
        client
            .get()
            .uri("/api/v1/persons/{personId}/account", OTHER_PERSON_ID)
            .exchange()
            .expectStatus()
            .isNotFound()
            .expectBody(String.class)
            .returnResult();
    assertThat(json.readTree(missing.getResponseBody()).path("code").asString())
        .isEqualTo("ACCOUNT_NOT_FOUND");
  }

  @Test
  void resendsPendingInvitationAndRefusesAcceptedInvitation() {
    UserAccount pending =
        UserAccount.create(PERSON_ID, "subject-invite", Set.of(Profile.INTERVENANT));
    stored.put(pending.id(), pending);

    client
        .post()
        .uri("/api/v1/persons/{personId}/account/invitation/resend", PERSON_ID)
        .exchange()
        .expectStatus()
        .isOk();
    assertThat(activationSubjects).containsExactly("subject-invite");

    UserAccount accepted = pending.acceptInvitation();
    stored.clear();
    stored.put(accepted.id(), accepted);

    EntityExchangeResult<String> refused =
        client
            .post()
            .uri("/api/v1/persons/{personId}/account/invitation/resend", PERSON_ID)
            .exchange()
            .expectStatus()
            .isEqualTo(409)
            .expectBody(String.class)
            .returnResult();
    assertThat(json.readTree(refused.getResponseBody()).path("code").asString())
        .isEqualTo("INVITATION_ALREADY_ACCEPTED");
  }

  @Test
  void assignsAndRemovesProfileWithUpdatedProfilesInResponse() {
    storeAccount(Profile.INTERVENANT);

    JsonNode assigned =
        body(
            client
                .post()
                .uri("/api/v1/persons/{personId}/account/profiles", PERSON_ID)
                .contentType(MediaType.APPLICATION_JSON)
                .body("{\"profile\":\"PARENT_RESPONSABLE_LEGAL\"}")
                .exchange()
                .expectStatus()
                .isOk()
                .expectBody(String.class)
                .returnResult());
    assertThat(assigned.path("profiles").toString())
        .isEqualTo("[\"INTERVENANT\",\"ELEVE_ADHERENT\",\"PARENT_RESPONSABLE_LEGAL\"]");

    JsonNode removed =
        body(
            client
                .delete()
                .uri(
                    "/api/v1/persons/{personId}/account/profiles/{profile}",
                    PERSON_ID,
                    "PARENT_RESPONSABLE_LEGAL")
                .exchange()
                .expectStatus()
                .isOk()
                .expectBody(String.class)
                .returnResult());
    assertThat(removed.path("profiles").toString())
        .isEqualTo("[\"INTERVENANT\",\"ELEVE_ADHERENT\"]");
    assertThat(auditEvents)
        .hasSize(2)
        .allSatisfy(event -> {
          assertThat(event.actor()).isEqualTo(ADMIN_SUBJECT);
          assertThat(event.eventType()).isEqualTo(AuditEventType.ACCOUNT_PROFILES_CHANGED);
        });
  }

  @Test
  void mapsProfileConflictsAndValidationErrors() {
    storeAccount(Profile.INTERVENANT);

    assertErrorCode(
        client
            .post()
            .uri("/api/v1/persons/{personId}/account/profiles", PERSON_ID)
            .contentType(MediaType.APPLICATION_JSON)
            .body("{\"profile\":\"INTERVENANT\"}")
            .exchange()
            .expectStatus()
            .isEqualTo(409)
            .expectBody(String.class)
            .returnResult(),
        "PROFILE_ALREADY_ASSIGNED");
    assertErrorCode(
        client
            .delete()
            .uri("/api/v1/persons/{personId}/account/profiles/ELEVE_ADHERENT", PERSON_ID)
            .exchange()
            .expectStatus()
            .isEqualTo(409)
            .expectBody(String.class)
            .returnResult(),
        "SELF_SERVICE_PROFILE_REQUIRED");
    assertErrorCode(
        client
            .delete()
            .uri("/api/v1/persons/{personId}/account/profiles/PARENT_RESPONSABLE_LEGAL", PERSON_ID)
            .exchange()
            .expectStatus()
            .isEqualTo(409)
            .expectBody(String.class)
            .returnResult(),
        "PROFILE_NOT_ASSIGNED");
    assertErrorCode(
        client
            .delete()
            .uri("/api/v1/persons/{personId}/account/profiles/INCONNU", PERSON_ID)
            .exchange()
            .expectStatus()
            .isNotFound()
            .expectBody(String.class)
            .returnResult(),
        "PROFILE_NOT_FOUND");

    EntityExchangeResult<String> missingProfile =
        client
            .post()
            .uri("/api/v1/persons/{personId}/account/profiles", PERSON_ID)
            .contentType(MediaType.APPLICATION_JSON)
            .body("{}")
            .exchange()
            .expectStatus()
            .isBadRequest()
            .expectBody(String.class)
            .returnResult();
    JsonNode validation = body(missingProfile);
    assertThat(validation.path("code").asString()).isEqualTo("VALIDATION_ERROR");
    assertThat(validation.path("details").get(0).path("field").asString()).isEqualTo("profile");
    assertThat(validation.path("details").get(0).path("code").asString()).isEqualTo("REQUIRED");
    assertThat(auditEvents).isEmpty();
  }

  @Test
  void deactivatesAndReactivatesAccount() {
    storeAccount(Profile.INTERVENANT);

    JsonNode disabled =
        body(
            client
                .post()
                .uri("/api/v1/persons/{personId}/account/deactivate", PERSON_ID)
                .exchange()
                .expectStatus()
                .isOk()
                .expectBody(String.class)
                .returnResult());
    assertThat(disabled.path("status").asString()).isEqualTo("DISABLED");
    assertThat(disabledSubjects).containsExactly("subject-invite");

    JsonNode reactivated =
        body(
            client
                .post()
                .uri("/api/v1/persons/{personId}/account/reactivate", PERSON_ID)
                .exchange()
                .expectStatus()
                .isOk()
                .expectBody(String.class)
                .returnResult());
    assertThat(reactivated.path("status").asString()).isEqualTo("ACTIVE");
    assertThat(enabledSubjects).containsExactly("subject-invite");
    assertThat(auditEvents)
        .extracting(AuditEvent::eventType)
        .containsExactly(AuditEventType.ACCOUNT_DISABLED, AuditEventType.ACCOUNT_REACTIVATED);
  }

  @Test
  void mapsAccountLifecycleStateConflicts() {
    storeAccount(Profile.INTERVENANT);

    assertErrorCode(
        client
            .post()
            .uri("/api/v1/persons/{personId}/account/reactivate", PERSON_ID)
            .exchange()
            .expectStatus()
            .isEqualTo(409)
            .expectBody(String.class)
            .returnResult(),
        "ACCOUNT_ALREADY_ACTIVE");
    client
        .post()
        .uri("/api/v1/persons/{personId}/account/deactivate", PERSON_ID)
        .exchange()
        .expectStatus()
        .isOk();
    assertErrorCode(
        client
            .post()
            .uri("/api/v1/persons/{personId}/account/deactivate", PERSON_ID)
            .exchange()
            .expectStatus()
            .isEqualTo(409)
            .expectBody(String.class)
            .returnResult(),
        "ACCOUNT_ALREADY_DISABLED");
  }

  @Test
  void revokesAccountSessions() {
    storeAccount(Profile.INTERVENANT);

    client
        .post()
        .uri("/api/v1/persons/{personId}/account/sessions/revoke", PERSON_ID)
        .exchange()
        .expectStatus()
        .isNoContent();

    assertThat(revokedSubjects).containsExactly("subject-invite");
    assertThat(auditEvents)
        .singleElement()
        .extracting(AuditEvent::eventType)
        .isEqualTo(AuditEventType.ACCOUNT_SESSIONS_REVOKED);
  }

  @Test
  void deletesAccountInKeycloakAndApplicationAndAuditsIt() {
    storeAccount(Profile.INTERVENANT);

    client
        .delete()
        .uri("/api/v1/persons/{personId}/account", PERSON_ID)
        .exchange()
        .expectStatus()
        .isNoContent();

    assertThat(deletedSubjects).containsExactly("subject-invite");
    assertThat(stored).isEmpty();
    assertThat(auditEvents)
        .singleElement()
        .satisfies(event -> {
          assertThat(event.eventType()).isEqualTo(AuditEventType.ACCOUNT_DELETED);
          assertThat(event.actor()).isEqualTo(ADMIN_SUBJECT);
          assertThat(event.personId()).isEqualTo(PERSON_ID);
        });
  }

  @Test
  void mapsDeleteErrorsForMissingAccountDeniedPermissionAndKeycloakOutage() {
    storeAccount(Profile.INTERVENANT);

    assertErrorCode(
        client
            .delete()
            .uri("/api/v1/persons/{personId}/account", OTHER_PERSON_ID)
            .exchange()
            .expectStatus()
            .isNotFound()
            .expectBody(String.class)
            .returnResult(),
        "ACCOUNT_NOT_FOUND");

    deny = true;
    client
        .delete()
        .uri("/api/v1/persons/{personId}/account", PERSON_ID)
        .exchange()
        .expectStatus()
        .isForbidden();
    assertThat(stored).hasSize(1);
    deny = false;

    keycloakUnavailable = true;
    assertErrorCode(
        client
            .delete()
            .uri("/api/v1/persons/{personId}/account", PERSON_ID)
            .exchange()
            .expectStatus()
            .isEqualTo(503)
            .expectBody(String.class)
            .returnResult(),
        "IDENTITY_PROVIDER_UNAVAILABLE");
    assertThat(stored).hasSize(1);
    assertThat(deletedSubjects).isEmpty();
    assertThat(auditEvents).isEmpty();
  }

  @Test
  void mapsDeniedPermissionAndMissingAccountForLifecycleOperations() {
    storeAccount(Profile.INTERVENANT);
    deny = true;

    assertErrorCode(
        client
            .post()
            .uri("/api/v1/persons/{personId}/account/profiles", PERSON_ID)
            .contentType(MediaType.APPLICATION_JSON)
            .body("{\"profile\":\"PARENT_RESPONSABLE_LEGAL\"}")
            .exchange()
            .expectStatus()
            .isForbidden()
            .expectBody(String.class)
            .returnResult(),
        "ACCESS_DENIED");
    client
        .delete()
        .uri("/api/v1/persons/{personId}/account/profiles/INTERVENANT", PERSON_ID)
        .exchange()
        .expectStatus()
        .isForbidden();
    client
        .post()
        .uri("/api/v1/persons/{personId}/account/deactivate", PERSON_ID)
        .exchange()
        .expectStatus()
        .isForbidden();
    client
        .post()
        .uri("/api/v1/persons/{personId}/account/reactivate", PERSON_ID)
        .exchange()
        .expectStatus()
        .isForbidden();
    client
        .post()
        .uri("/api/v1/persons/{personId}/account/sessions/revoke", PERSON_ID)
        .exchange()
        .expectStatus()
        .isForbidden();
    assertThat(disabledSubjects).isEmpty();
    assertThat(revokedSubjects).isEmpty();

    deny = false;
    assertErrorCode(
        client
            .post()
            .uri("/api/v1/persons/{personId}/account/sessions/revoke", OTHER_PERSON_ID)
            .exchange()
            .expectStatus()
            .isNotFound()
            .expectBody(String.class)
            .returnResult(),
        "ACCOUNT_NOT_FOUND");
  }

  @Test
  void mapsKeycloakOutageToServiceUnavailableForLifecycleOperations() {
    storeAccount(Profile.INTERVENANT);
    keycloakUnavailable = true;

    assertErrorCode(
        client
            .post()
            .uri("/api/v1/persons/{personId}/account/profiles", PERSON_ID)
            .contentType(MediaType.APPLICATION_JSON)
            .body("{\"profile\":\"ADMINISTRATEUR\"}")
            .exchange()
            .expectStatus()
            .isEqualTo(503)
            .expectBody(String.class)
            .returnResult(),
        "IDENTITY_PROVIDER_UNAVAILABLE");
    assertErrorCode(
        client
            .post()
            .uri("/api/v1/persons/{personId}/account/deactivate", PERSON_ID)
            .exchange()
            .expectStatus()
            .isEqualTo(503)
            .expectBody(String.class)
            .returnResult(),
        "IDENTITY_PROVIDER_UNAVAILABLE");
    assertErrorCode(
        client
            .post()
            .uri("/api/v1/persons/{personId}/account/sessions/revoke", PERSON_ID)
            .exchange()
            .expectStatus()
            .isEqualTo(503)
            .expectBody(String.class)
            .returnResult(),
        "IDENTITY_PROVIDER_UNAVAILABLE");
    stored.clear();
    stored.put(
        UUID.randomUUID(),
        UserAccount.create(PERSON_ID, "subject-invite", Set.of(Profile.INTERVENANT)).disable());
    assertErrorCode(
        client
            .post()
            .uri("/api/v1/persons/{personId}/account/reactivate", PERSON_ID)
            .exchange()
            .expectStatus()
            .isEqualTo(503)
            .expectBody(String.class)
            .returnResult(),
        "IDENTITY_PROVIDER_UNAVAILABLE");
  }

  private void storeAccount(String... profiles) {
    UserAccount account =
        UserAccount.create(PERSON_ID, "subject-invite", Set.of(profiles)).acceptInvitation();
    stored.put(account.id(), account);
  }

  private void assertErrorCode(EntityExchangeResult<String> response, String expectedCode) {
    JsonNode body = body(response);
    assertThat(body.path("code").asString()).isEqualTo(expectedCode);
  }

  private JsonNode body(EntityExchangeResult<String> response) {
    return json.readTree(response.getResponseBody());
  }
}
