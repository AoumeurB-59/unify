package fr.unify.identity.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import fr.unify.identity.domain.AuditEventType;
import fr.unify.identity.domain.EmailChangeChannel;
import fr.unify.identity.domain.EmailChangeRequest;
import fr.unify.identity.domain.Profile;
import fr.unify.identity.domain.UserAccount;
import fr.unify.shared.application.EmailChangeJobType;
import fr.unify.shared.application.EmailChangeJobs;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class RequestAdministrativeEmailChangeUseCaseTest {

  private static final UUID PERSON_ID = UUID.fromString("00000000-0000-0000-0000-000000000801");
  private static final UUID OTHER_PERSON_ID =
      UUID.fromString("00000000-0000-0000-0000-000000000802");
  private static final String ADMIN_SUBJECT = "subject-admin";
  private static final String CURRENT_EMAIL = "marie.dupont@example.test";
  private static final Instant NOW = Instant.parse("2026-12-26T10:00:00Z");

  private final FakeUserAccountRepository accounts = new FakeUserAccountRepository();
  private final FakePersonEmailDirectoryPort personEmails = new FakePersonEmailDirectoryPort();
  private final FakeIdentityProvider identityProvider = new FakeIdentityProvider();
  private final FakeEmailChangeRequestRepository requests = new FakeEmailChangeRequestRepository();
  private final FakeAuditLogRecorder auditLog = new FakeAuditLogRecorder();
  private final FakeDomainEventPublisher events = new FakeDomainEventPublisher();
  private final RequestAdministrativeEmailChangeUseCase useCase =
      new RequestAdministrativeEmailChangeUseCase(
          accounts,
          personEmails,
          identityProvider,
          requests,
          auditLog,
          events,
          Clock.fixed(NOW, ZoneOffset.UTC));

  @BeforeEach
  void setUp() {
    accounts.add(UserAccount.create(PERSON_ID, "subject-marie", Set.of(Profile.INTERVENANT)));
    personEmails.put(PERSON_ID, CURRENT_EMAIL);
  }

  @Test
  void createsAdministrativeRequestEvenForDisabledAccountAndPublishesJobsAndAudit() {
    accounts.add(
        UserAccount.create(PERSON_ID, "subject-marie", Set.of(Profile.INTERVENANT)).disable());

    Optional<PendingEmailChange> result =
        useCase.request(PERSON_ID, "  Nouvelle.Adresse@Example.TEST ", "ar", ADMIN_SUBJECT);

    assertThat(result)
        .contains(
            new PendingEmailChange(
                "nouvelle.adresse@example.test", NOW.plus(Duration.ofHours(24))));
    EmailChangeRequest saved = requests.findByPersonId(PERSON_ID).orElseThrow();
    assertThat(saved.newEmail()).isEqualTo("nouvelle.adresse@example.test");
    assertThat(saved.language().code()).isEqualTo("ar");
    assertThat(saved.requestedBy()).isEqualTo(ADMIN_SUBJECT);
    assertThat(saved.channel()).isEqualTo(EmailChangeChannel.ADMINISTRATION);
    assertThat(saved.tokenHash()).isNull();
    assertThat(events.events())
        .containsExactly(
            EmailChangeJobs.verification(saved.id()), EmailChangeJobs.notification(saved.id()));
    assertThat(events.events())
        .extracting(event -> event.type())
        .containsExactly(
            EmailChangeJobType.EMAIL_CHANGE_VERIFICATION.name(),
            EmailChangeJobType.EMAIL_CHANGE_NOTIFICATION.name());
    assertThat(auditLog.events())
        .singleElement()
        .satisfies(event -> {
          assertThat(event.actor()).isEqualTo(ADMIN_SUBJECT);
          assertThat(event.eventType()).isEqualTo(AuditEventType.PERSON_EMAIL_CHANGE_REQUESTED);
          assertThat(event.personId()).isEqualTo(PERSON_ID);
          assertThat(event.details()).isEqualTo(Map.of("channel", "ADMINISTRATION"));
        });
  }

  @Test
  void createsEnglishAdministrativeRequestStoresLanguageAndPublishesSameMinimalJobs() {
    Optional<PendingEmailChange> result =
        useCase.request(PERSON_ID, "nouvelle.en@example.test", "en", ADMIN_SUBJECT);

    assertThat(result).isPresent();
    EmailChangeRequest saved = requests.findByPersonId(PERSON_ID).orElseThrow();
    assertThat(saved.language().code()).isEqualTo("en");
    assertThat(saved.channel()).isEqualTo(EmailChangeChannel.ADMINISTRATION);
    assertThat(events.events())
        .containsExactly(
            EmailChangeJobs.verification(saved.id()), EmailChangeJobs.notification(saved.id()));
    assertThat(events.events())
        .allSatisfy(event -> assertThat(event.payload()).containsOnlyKeys("requestId"));
  }

  @Test
  void ignoresAddressEqualToCurrentAsNoOpWithoutWriteAuditOrJobs() {
    Optional<PendingEmailChange> result =
        useCase.request(PERSON_ID, "  MARIE.DUPONT@Example.TEST ", null, ADMIN_SUBJECT);

    assertThat(result).isEmpty();
    assertThat(requests.size()).isZero();
    assertThat(events.events()).isEmpty();
    assertThat(auditLog.events()).isEmpty();
    assertThat(requests.deleteExpiredCalls()).isZero();
  }

  @Test
  void replacesPendingRequestWithNewIdJobsAndAuditsOnlyOnTargetChange() {
    PendingEmailChange first =
        useCase.request(PERSON_ID, "nouvelle@example.test", "fr", ADMIN_SUBJECT).orElseThrow();
    EmailChangeRequest firstRequest = requests.findByPersonId(PERSON_ID).orElseThrow();

    PendingEmailChange second =
        useCase.request(PERSON_ID, "nouvelle@example.test", "ar", ADMIN_SUBJECT).orElseThrow();
    EmailChangeRequest secondRequest = requests.findByPersonId(PERSON_ID).orElseThrow();

    assertThat(secondRequest.id()).isNotEqualTo(firstRequest.id());
    assertThat(second.pendingEmail()).isEqualTo(first.pendingEmail());
    assertThat(requests.size()).isEqualTo(1);
    assertThat(events.events()).hasSize(4);
    assertThat(auditLog.events())
        .extracting(AuditEvent::eventType)
        .containsExactly(AuditEventType.PERSON_EMAIL_CHANGE_REQUESTED);

    useCase.request(PERSON_ID, "seconde@example.test", null, ADMIN_SUBJECT);
    assertThat(auditLog.events())
        .extracting(AuditEvent::eventType)
        .containsExactly(
            AuditEventType.PERSON_EMAIL_CHANGE_REQUESTED,
            AuditEventType.PERSON_EMAIL_CHANGE_REQUESTED);
  }

  @Test
  void purgesExpiredRequestsOpportunistically() {
    requests.add(
        EmailChangeRequest.create(
            OTHER_PERSON_ID,
            "expiree@example.test",
            null,
            "subject-autre",
            EmailChangeChannel.SELF_SERVICE,
            NOW.minus(Duration.ofHours(25))));

    useCase.request(PERSON_ID, "nouvelle@example.test", null, ADMIN_SUBJECT);

    assertThat(requests.deleteExpiredCalls()).isEqualTo(1);
    assertThat(requests.findByNewEmail("expiree@example.test")).isEmpty();
  }

  @Test
  void refusesAddressUsedByAnotherPersonPendingRequestKeycloakUserOrProviderOutage() {
    personEmails.put(OTHER_PERSON_ID, "prise.personne@example.test");
    assertThatThrownBy(
            () -> useCase.request(PERSON_ID, "prise.personne@example.test", null, ADMIN_SUBJECT))
        .isInstanceOf(PersonEmailAlreadyExistsException.class);

    requests.add(
        EmailChangeRequest.create(
            OTHER_PERSON_ID,
            "ciblee@example.test",
            null,
            "subject-autre",
            EmailChangeChannel.SELF_SERVICE,
            NOW));
    assertThatThrownBy(() -> useCase.request(PERSON_ID, "ciblee@example.test", null, ADMIN_SUBJECT))
        .isInstanceOf(PersonEmailAlreadyExistsException.class);

    identityProvider.existingSubject(Optional.of("subject-autre"));
    assertThatThrownBy(
            () -> useCase.request(PERSON_ID, "keycloak@example.test", null, ADMIN_SUBJECT))
        .isInstanceOf(PersonEmailAlreadyExistsException.class);

    identityProvider.existingSubject(Optional.of("subject-marie"));
    assertThat(useCase.request(PERSON_ID, "meme.utilisateur@example.test", null, ADMIN_SUBJECT))
        .isPresent();

    identityProvider.failKeycloak(true);
    assertThatThrownBy(
            () -> useCase.request(PERSON_ID, "indisponible@example.test", null, ADMIN_SUBJECT))
        .isInstanceOf(IdentityProviderException.class);
  }

  @Test
  void refusesUnknownAnonymizedAndValidationErrors() {
    assertThatThrownBy(
            () -> useCase.request(UUID.randomUUID(), "nouvelle@example.test", null, ADMIN_SUBJECT))
        .isInstanceOf(fr.unify.identity.application.PersonNotFoundException.class);

    personEmails.putAnonymized(OTHER_PERSON_ID, "anonyme@example.test");
    accounts.add(
        UserAccount.create(OTHER_PERSON_ID, "subject-anonyme", Set.of(Profile.INTERVENANT)));
    assertThatThrownBy(
            () -> useCase.request(OTHER_PERSON_ID, "nouvelle@example.test", null, ADMIN_SUBJECT))
        .isInstanceOf(PersonProfileAnonymizedException.class);

    assertThatThrownBy(() -> useCase.request(PERSON_ID, "pas-un-email", "de", ADMIN_SUBJECT))
        .isInstanceOf(fr.unify.identity.domain.EmailChangeRequestValidationException.class);
  }
}
