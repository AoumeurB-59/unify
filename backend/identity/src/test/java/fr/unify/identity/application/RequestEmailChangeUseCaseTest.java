package fr.unify.identity.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import fr.unify.identity.domain.AccountStatus;
import fr.unify.identity.domain.AuditEventType;
import fr.unify.identity.domain.EmailChangeChannel;
import fr.unify.identity.domain.EmailChangeRequest;
import fr.unify.identity.domain.EmailChangeRequestFieldError;
import fr.unify.identity.domain.EmailChangeRequestValidationException;
import fr.unify.identity.domain.InvitationStatus;
import fr.unify.identity.domain.Profile;
import fr.unify.identity.domain.UserAccount;
import fr.unify.shared.application.EmailChangeJobType;
import fr.unify.shared.application.EmailChangeJobs;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class RequestEmailChangeUseCaseTest {

  private static final UUID PERSON_ID = UUID.fromString("00000000-0000-0000-0000-000000000701");
  private static final UUID OTHER_PERSON_ID =
      UUID.fromString("00000000-0000-0000-0000-000000000702");
  private static final String SUBJECT = "subject-marie";
  private static final String CURRENT_EMAIL = "marie.dupont@example.test";
  private static final Instant NOW = Instant.parse("2026-12-26T10:00:00Z");

  private final FakeUserAccountRepository accounts = new FakeUserAccountRepository();
  private final FakePersonEmailDirectoryPort personEmails = new FakePersonEmailDirectoryPort();
  private final FakeIdentityProvider identityProvider = new FakeIdentityProvider();
  private final FakeEmailChangeRequestRepository requests = new FakeEmailChangeRequestRepository();
  private final FakeAuditLogRecorder auditLog = new FakeAuditLogRecorder();
  private final FakeDomainEventPublisher events = new FakeDomainEventPublisher();
  private Optional<String> subject = Optional.of(SUBJECT);
  private final RequestEmailChangeUseCase useCase =
      new RequestEmailChangeUseCase(
          () -> subject,
          accounts,
          personEmails,
          identityProvider,
          requests,
          auditLog,
          events,
          Clock.fixed(NOW, ZoneOffset.UTC));

  @BeforeEach
  void setUp() {
    accounts.add(
        UserAccount.create(PERSON_ID, SUBJECT, Set.of(Profile.INTERVENANT)).acceptInvitation());
    personEmails.put(PERSON_ID, CURRENT_EMAIL);
  }

  @Test
  void createsRequestPublishesBothJobsAndAuditsRequestedWithChannelOnly() {
    Optional<PendingEmailChange> result =
        useCase.request(new RequestEmailChange("  Nouvelle.Adresse@Example.TEST ", "ar"));

    assertThat(result)
        .contains(
            new PendingEmailChange(
                "nouvelle.adresse@example.test", NOW.plus(Duration.ofHours(24))));
    EmailChangeRequest saved = requests.findByPersonId(PERSON_ID).orElseThrow();
    assertThat(saved.newEmail()).isEqualTo("nouvelle.adresse@example.test");
    assertThat(saved.language().code()).isEqualTo("ar");
    assertThat(saved.requestedBy()).isEqualTo(SUBJECT);
    assertThat(saved.channel()).isEqualTo(EmailChangeChannel.SELF_SERVICE);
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
          assertThat(event.actor()).isEqualTo(SUBJECT);
          assertThat(event.eventType()).isEqualTo(AuditEventType.PERSON_EMAIL_CHANGE_REQUESTED);
          assertThat(event.personId()).isEqualTo(PERSON_ID);
          assertThat(event.details())
              .containsExactlyEntriesOf(java.util.Map.of("channel", "SELF_SERVICE"));
        });
  }

  @Test
  void createsEnglishRequestStoresLanguageAndPublishesSameMinimalJobs() {
    Optional<PendingEmailChange> result =
        useCase.request(new RequestEmailChange("nouvelle.en@example.test", "en"));

    assertThat(result).isPresent();
    EmailChangeRequest saved = requests.findByPersonId(PERSON_ID).orElseThrow();
    assertThat(saved.language().code()).isEqualTo("en");
    assertThat(saved.newEmail()).isEqualTo("nouvelle.en@example.test");
    assertThat(events.events())
        .containsExactly(
            EmailChangeJobs.verification(saved.id()), EmailChangeJobs.notification(saved.id()));
    assertThat(events.events())
        .allSatisfy(event -> assertThat(event.payload()).containsOnlyKeys("requestId"));
  }

  @Test
  void ignoresAddressEqualToCurrentAsNoOpWithoutWriteAuditOrJobs() {
    Optional<PendingEmailChange> result =
        useCase.request(new RequestEmailChange("  MARIE.DUPONT@Example.TEST ", null));

    assertThat(result).isEmpty();
    assertThat(requests.size()).isZero();
    assertThat(events.events()).isEmpty();
    assertThat(auditLog.events()).isEmpty();
    assertThat(requests.deleteExpiredCalls()).isZero();
  }

  @Test
  void replacesPendingRequestForSameTargetWithNewIdJobsAndNoSecondRequestedAudit() {
    PendingEmailChange first =
        useCase.request(new RequestEmailChange("nouvelle@example.test", "fr")).orElseThrow();
    EmailChangeRequest firstRequest = requests.findByPersonId(PERSON_ID).orElseThrow();

    PendingEmailChange second =
        useCase.request(new RequestEmailChange("nouvelle@example.test", "ar")).orElseThrow();
    EmailChangeRequest secondRequest = requests.findByPersonId(PERSON_ID).orElseThrow();

    assertThat(secondRequest.id()).isNotEqualTo(firstRequest.id());
    assertThat(second.pendingEmail()).isEqualTo(first.pendingEmail());
    assertThat(requests.size()).isEqualTo(1);
    assertThat(events.events()).hasSize(4);
    assertThat(events.events().subList(2, 4))
        .containsExactly(
            EmailChangeJobs.verification(secondRequest.id()),
            EmailChangeJobs.notification(secondRequest.id()));
    assertThat(auditLog.events())
        .extracting(AuditEvent::eventType)
        .containsExactly(AuditEventType.PERSON_EMAIL_CHANGE_REQUESTED);
  }

  @Test
  void auditsRequestedAgainWhenTargetAddressChanges() {
    useCase.request(new RequestEmailChange("premiere@example.test", null));
    useCase.request(new RequestEmailChange("seconde@example.test", null));

    assertThat(requests.findByPersonId(PERSON_ID).orElseThrow().newEmail())
        .isEqualTo("seconde@example.test");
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

    useCase.request(new RequestEmailChange("nouvelle@example.test", null));

    assertThat(requests.deleteExpiredCalls()).isEqualTo(1);
    assertThat(requests.findByNewEmail("expiree@example.test")).isEmpty();
  }

  @Test
  void refusesEmailAlreadyUsedByAnotherPerson() {
    personEmails.put(OTHER_PERSON_ID, "prise@example.test");

    assertThatThrownBy(() -> useCase.request(new RequestEmailChange("prise@example.test", null)))
        .isInstanceOf(PersonEmailAlreadyExistsException.class);
    assertThat(requests.size()).isZero();
    assertThat(events.events()).isEmpty();
    assertThat(auditLog.events()).isEmpty();
  }

  @Test
  void refusesEmailHeldByForeignKeycloakUserButAllowsOwnSubject() {
    identityProvider.existingSubject(Optional.of("subject-etranger"));

    assertThatThrownBy(() -> useCase.request(new RequestEmailChange("prise@example.test", null)))
        .isInstanceOf(PersonEmailAlreadyExistsException.class);
    assertThat(requests.size()).isZero();

    identityProvider.existingSubject(Optional.of(SUBJECT));
    assertThat(useCase.request(new RequestEmailChange("prise@example.test", null))).isPresent();
  }

  @Test
  void refusesEmailTargetedByAnotherPendingRequestButReplacesOwnRequest() {
    personEmails.put(OTHER_PERSON_ID, "autre.personne@example.test");
    accounts.add(
        UserAccount.create(OTHER_PERSON_ID, "subject-autre", Set.of(Profile.INTERVENANT))
            .acceptInvitation());
    requests.add(
        EmailChangeRequest.create(
            OTHER_PERSON_ID,
            "cible@example.test",
            null,
            "subject-autre",
            EmailChangeChannel.SELF_SERVICE,
            NOW));

    assertThatThrownBy(() -> useCase.request(new RequestEmailChange("cible@example.test", null)))
        .isInstanceOf(PersonEmailAlreadyExistsException.class);

    requests.add(
        EmailChangeRequest.create(
            PERSON_ID,
            "ma.cible@example.test",
            null,
            SUBJECT,
            EmailChangeChannel.SELF_SERVICE,
            NOW));
    assertThat(useCase.request(new RequestEmailChange("ma.cible@example.test", null))).isPresent();
    assertThat(requests.findByPersonId(PERSON_ID)).isPresent();
  }

  @Test
  void refusesAnonymizedPersonWithoutWriteOrAudit() {
    personEmails.putAnonymized(PERSON_ID, "anonyme@example.test");

    assertThatThrownBy(() -> useCase.request(new RequestEmailChange("nouvelle@example.test", null)))
        .isInstanceOf(PersonProfileAnonymizedException.class);
    assertThat(requests.size()).isZero();
    assertThat(events.events()).isEmpty();
    assertThat(auditLog.events()).isEmpty();
  }

  @Test
  void failsWhenPersonOfAccountIsMissing() {
    FakePersonEmailDirectoryPort emptyPersonEmails = new FakePersonEmailDirectoryPort();
    RequestEmailChangeUseCase missingPersonUseCase =
        new RequestEmailChangeUseCase(
            () -> subject,
            accounts,
            emptyPersonEmails,
            identityProvider,
            requests,
            auditLog,
            events,
            Clock.fixed(NOW, ZoneOffset.UTC));

    assertThatThrownBy(() ->
            missingPersonUseCase.request(new RequestEmailChange("nouvelle@example.test", null)))
        .isInstanceOf(IllegalStateException.class);
    assertThat(requests.size()).isZero();
    assertThat(auditLog.events()).isEmpty();
  }

  @Test
  void refusesDisabledAccountWithAccessDeniedAuditAndMissingAccount() {
    subject = Optional.of("subject-sans-compte");
    assertThatThrownBy(() -> useCase.request(new RequestEmailChange("nouvelle@example.test", null)))
        .isInstanceOf(AccountNotFoundException.class);

    subject = Optional.of("subject-desactive");
    accounts.add(
        UserAccount.reconstitute(
            UUID.randomUUID(),
            PERSON_ID,
            "subject-desactive",
            AccountStatus.DISABLED,
            InvitationStatus.ACCEPTED,
            NOW,
            Set.of(Profile.ELEVE_ADHERENT)));
    assertThatThrownBy(() -> useCase.request(new RequestEmailChange("nouvelle@example.test", null)))
        .isInstanceOf(fr.unify.shared.application.AccessDeniedException.class);
    assertThat(auditLog.events())
        .singleElement()
        .satisfies(event -> {
          assertThat(event.eventType()).isEqualTo(AuditEventType.ACCESS_DENIED);
          assertThat(event.details()).containsEntry("reason", "ACCOUNT_DISABLED");
        });
  }

  @Test
  void propagatesValidationErrorsWithoutWriteAuditOrJobs() {
    assertThatThrownBy(() -> useCase.request(new RequestEmailChange("", "de")))
        .isInstanceOf(EmailChangeRequestValidationException.class)
        .satisfies(exception -> {
          EmailChangeRequestValidationException invalid =
              (EmailChangeRequestValidationException) exception;
          assertThat(invalid.errors())
              .containsExactly(
                  new EmailChangeRequestFieldError("email", "REQUIRED"),
                  new EmailChangeRequestFieldError("language", "INVALID_LANGUAGE"));
        });
    assertThat(requests.size()).isZero();
    assertThat(events.events()).isEmpty();
    assertThat(auditLog.events()).isEmpty();
  }

  @Test
  void propagatesIdentityProviderUnavailableWithoutWrite() {
    identityProvider.failKeycloak(true);

    assertThatThrownBy(() -> useCase.request(new RequestEmailChange("nouvelle@example.test", null)))
        .isInstanceOf(IdentityProviderException.class);
    assertThat(requests.size()).isZero();
    assertThat(events.events()).isEmpty();
    assertThat(auditLog.events()).isEmpty();
  }

  @Test
  void rejectsBlankRequesterSubjectThroughExistingAccessRules() {
    subject = Optional.empty();

    assertThatThrownBy(() -> useCase.request(new RequestEmailChange("nouvelle@example.test", null)))
        .isInstanceOf(fr.unify.shared.application.AccessDeniedException.class);
    assertThat(requests.size()).isZero();
  }
}
