package fr.unify.identity.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import fr.unify.identity.domain.AccountStatus;
import fr.unify.identity.domain.AuditEventType;
import fr.unify.identity.domain.InvitationStatus;
import fr.unify.identity.domain.Profile;
import fr.unify.identity.domain.UserAccount;
import fr.unify.shared.application.AccessDeniedException;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class UpdateMyPersonUseCaseTest {

  private static final UUID PERSON_ID = UUID.fromString("00000000-0000-0000-0000-000000000310");
  private static final String SUBJECT = "subject-profil";
  private static final LocalDate BIRTH_DATE = LocalDate.of(1990, 5, 12);
  private static final Instant NOW = Instant.parse("2026-12-26T10:00:00Z");
  private static final PersonSummary INITIAL_PERSON =
      new PersonSummary(
          PERSON_ID,
          "Dupont",
          "Marie",
          BIRTH_DATE,
          "marie.dupont@example.test",
          "+33 6 12 34 56 78");

  private final FakeUserAccountRepository accounts = new FakeUserAccountRepository();
  private final FakeProfileRepository profiles = FakeProfileRepository.withBuiltIns();
  private final FakePermissionMatrixRepository permissions = new FakePermissionMatrixRepository();
  private final FakeAuditLogRecorder auditLog = new FakeAuditLogRecorder();
  private final FakeEmailChangeRequestRepository emailChanges =
      new FakeEmailChangeRequestRepository();
  private final PendingEmailChangeLookup pendingEmailChanges =
      new PendingEmailChangeLookup(emailChanges, Clock.fixed(NOW, ZoneOffset.UTC));
  private final List<PortCall> portCalls = new ArrayList<>();
  private PersonProfileUpdateResult portResult =
      new PersonProfileUpdateResult(INITIAL_PERSON, List.of());
  private RuntimeException portFailure;
  private Optional<String> subject = Optional.of(SUBJECT);
  private final PersonProfileUpdatePort personProfileUpdatePort =
      (personId, update) -> {
        portCalls.add(new PortCall(personId, update));
        if (portFailure != null) {
          throw portFailure;
        }
        return portResult;
      };
  private final AcceptPendingInvitationUseCase acceptPendingInvitation =
      new AcceptPendingInvitationUseCase(accounts, auditLog);
  private final UpdateMyPersonUseCase useCase =
      new UpdateMyPersonUseCase(
          () -> subject,
          accounts,
          profiles,
          permissions,
          personProfileUpdatePort,
          auditLog,
          acceptPendingInvitation,
          pendingEmailChanges);

  private void addActiveAccount() {
    accounts.add(
        UserAccount.create(PERSON_ID, SUBJECT, Set.of(Profile.INTERVENANT, Profile.ELEVE_ADHERENT))
            .acceptInvitation());
  }

  @Test
  void updatesPersonAndRecordsPersonUpdatedWithChangedFieldNamesOnly() {
    addActiveAccount();
    PersonSummary updated =
        new PersonSummary(
            PERSON_ID, "Martin", "Claire", BIRTH_DATE, "marie.dupont@example.test", null);
    portResult = new PersonProfileUpdateResult(updated, List.of("lastName", "firstName", "phone"));

    MyProfile profile = useCase.update(new UpdateMyPerson(" Martin ", "Claire", BIRTH_DATE, null));

    assertThat(portCalls)
        .containsExactly(
            new PortCall(
                PERSON_ID, new PersonProfileUpdate(" Martin ", "Claire", BIRTH_DATE, null)));
    assertThat(profile.personId()).isEqualTo(PERSON_ID);
    assertThat(profile.lastName()).isEqualTo("Martin");
    assertThat(profile.firstName()).isEqualTo("Claire");
    assertThat(profile.birthDate()).isEqualTo(BIRTH_DATE);
    assertThat(profile.email()).isEqualTo("marie.dupont@example.test");
    assertThat(profile.phone()).isNull();
    assertThat(profile.profiles()).containsExactly(Profile.INTERVENANT, Profile.ELEVE_ADHERENT);
    assertThat(profile.pendingEmail()).isNull();
    assertThat(profile.pendingEmailExpiresAt()).isNull();
    assertThat(auditLog.events())
        .singleElement()
        .satisfies(event -> {
          assertThat(event.actor()).isEqualTo(SUBJECT);
          assertThat(event.eventType()).isEqualTo(AuditEventType.PERSON_UPDATED);
          assertThat(event.personId()).isEqualTo(PERSON_ID);
          assertThat(event.details()).containsOnlyKeys("fields");
          assertThat(event.details()).containsEntry("fields", "lastName,firstName,phone");
        });
  }

  @Test
  void auditsOnlyBirthDateWhenOnlyBirthDateChanges() {
    addActiveAccount();
    LocalDate newBirthDate = LocalDate.of(1991, 6, 15);
    PersonSummary updated =
        new PersonSummary(
            PERSON_ID,
            "Dupont",
            "Marie",
            newBirthDate,
            "marie.dupont@example.test",
            "+33 6 12 34 56 78");
    portResult = new PersonProfileUpdateResult(updated, List.of("birthDate"));

    MyProfile profile = useCase.update(new UpdateMyPerson("Dupont", "Marie", newBirthDate, null));

    assertThat(portCalls)
        .containsExactly(
            new PortCall(
                PERSON_ID, new PersonProfileUpdate("Dupont", "Marie", newBirthDate, null)));
    assertThat(profile.birthDate()).isEqualTo(newBirthDate);
    assertThat(profile.email()).isEqualTo("marie.dupont@example.test");
    assertThat(auditLog.events())
        .singleElement()
        .satisfies(event -> {
          assertThat(event.eventType()).isEqualTo(AuditEventType.PERSON_UPDATED);
          assertThat(event.details()).containsEntry("fields", "birthDate");
        });
  }

  @Test
  void recordsUpdatedAuditWithOnlyChangedFieldsWhenPhoneIsErased() {
    addActiveAccount();
    PersonSummary updated =
        new PersonSummary(
            PERSON_ID, "Dupont", "Marie", BIRTH_DATE, "marie.dupont@example.test", null);
    portResult = new PersonProfileUpdateResult(updated, List.of("phone"));

    MyProfile profile = useCase.update(new UpdateMyPerson("Dupont", "Marie", BIRTH_DATE, ""));

    assertThat(profile.phone()).isNull();
    assertThat(auditLog.events())
        .singleElement()
        .satisfies(event -> {
          assertThat(event.eventType()).isEqualTo(AuditEventType.PERSON_UPDATED);
          assertThat(event.details()).containsEntry("fields", "phone");
        });
  }

  @Test
  void doesNotAuditWhenNothingChanged() {
    addActiveAccount();
    portResult = new PersonProfileUpdateResult(INITIAL_PERSON, List.of());

    MyProfile profile =
        useCase.update(new UpdateMyPerson("Dupont", "Marie", BIRTH_DATE, "0612345678"));

    assertThat(profile.phone()).isEqualTo("+33 6 12 34 56 78");
    assertThat(auditLog.events()).isEmpty();
  }

  @Test
  void refusesWhenNoSubjectIsAuthenticated() {
    subject = Optional.empty();

    assertThatThrownBy(
            () -> useCase.update(new UpdateMyPerson("Dupont", "Marie", BIRTH_DATE, null)))
        .isInstanceOf(AccessDeniedException.class);
    assertThat(portCalls).isEmpty();
    assertThat(auditLog.events())
        .singleElement()
        .satisfies(event -> {
          assertThat(event.actor()).isEqualTo("anonymous");
          assertThat(event.details()).containsEntry("reason", "UNAUTHENTICATED");
        });
  }

  @Test
  void refusesWhenSubjectHasNoAccount() {
    subject = Optional.of("subject-sans-compte");

    assertThatThrownBy(
            () -> useCase.update(new UpdateMyPerson("Dupont", "Marie", BIRTH_DATE, null)))
        .isInstanceOf(AccountNotFoundException.class);
    assertThat(portCalls).isEmpty();
    assertThat(auditLog.events()).isEmpty();
  }

  @Test
  void refusesDisabledAccountWithAccessDeniedAudit() {
    accounts.add(
        UserAccount.reconstitute(
            UUID.randomUUID(),
            PERSON_ID,
            SUBJECT,
            AccountStatus.DISABLED,
            InvitationStatus.ACCEPTED,
            Instant.parse("2026-01-15T10:15:30Z"),
            Set.of(Profile.ELEVE_ADHERENT)));

    assertThatThrownBy(
            () -> useCase.update(new UpdateMyPerson("Dupont", "Marie", BIRTH_DATE, null)))
        .isInstanceOf(AccessDeniedException.class);
    assertThat(portCalls).isEmpty();
    assertThat(auditLog.events())
        .singleElement()
        .satisfies(event -> {
          assertThat(event.actor()).isEqualTo(SUBJECT);
          assertThat(event.personId()).isEqualTo(PERSON_ID);
          assertThat(event.details()).containsEntry("reason", "ACCOUNT_DISABLED");
        });
  }

  @Test
  void propagatesValidationErrorsWithoutAuditing() {
    addActiveAccount();
    portFailure =
        new PersonProfileValidationException(
            List.of(new PersonProfileFieldError("lastName", "REQUIRED")));

    assertThatThrownBy(() -> useCase.update(new UpdateMyPerson(" ", "Marie", BIRTH_DATE, null)))
        .isInstanceOf(PersonProfileValidationException.class);
    assertThat(auditLog.events()).isEmpty();
  }

  @Test
  void propagatesAnonymizedRefusalWithoutAuditingPersonUpdate() {
    addActiveAccount();
    portFailure = new PersonProfileAnonymizedException();

    assertThatThrownBy(
            () -> useCase.update(new UpdateMyPerson("Dupont", "Marie", BIRTH_DATE, null)))
        .isInstanceOf(PersonProfileAnonymizedException.class);
    assertThat(auditLog.events()).isEmpty();
  }

  @Test
  void acceptsPendingInvitationAlongWithEffectiveUpdate() {
    accounts.add(UserAccount.create(PERSON_ID, SUBJECT, Set.of(Profile.INTERVENANT)));
    PersonSummary updated =
        new PersonSummary(
            PERSON_ID, "Martin", "Marie", BIRTH_DATE, "marie.dupont@example.test", null);
    portResult = new PersonProfileUpdateResult(updated, List.of("lastName"));

    useCase.update(new UpdateMyPerson("Martin", "Marie", BIRTH_DATE, null));

    assertThat(accounts.findBySubject(SUBJECT))
        .get()
        .extracting(UserAccount::invitationStatus)
        .isEqualTo(InvitationStatus.ACCEPTED);
    assertThat(auditLog.events())
        .extracting(AuditEvent::eventType)
        .containsExactly(AuditEventType.INVITATION_ACCEPTED, AuditEventType.PERSON_UPDATED);
  }

  @Test
  void doesNotAcceptPendingInvitationWhenNothingChanges() {
    accounts.add(UserAccount.create(PERSON_ID, SUBJECT, Set.of(Profile.INTERVENANT)));
    portResult = new PersonProfileUpdateResult(INITIAL_PERSON, List.of());

    useCase.update(new UpdateMyPerson("Dupont", "Marie", BIRTH_DATE, "+33 6 12 34 56 78"));

    assertThat(accounts.findBySubject(SUBJECT))
        .get()
        .extracting(UserAccount::invitationStatus)
        .isEqualTo(InvitationStatus.PENDING);
    assertThat(accounts.saveCount()).isZero();
    assertThat(auditLog.events()).isEmpty();
  }

  @Test
  void doesNotAcceptPendingInvitationWhenUpdateIsRefused() {
    accounts.add(UserAccount.create(PERSON_ID, SUBJECT, Set.of(Profile.INTERVENANT)));
    portFailure =
        new PersonProfileValidationException(
            List.of(new PersonProfileFieldError("lastName", "REQUIRED")));

    assertThatThrownBy(() -> useCase.update(new UpdateMyPerson(" ", "Marie", BIRTH_DATE, null)))
        .isInstanceOf(PersonProfileValidationException.class);
    assertThat(accounts.findBySubject(SUBJECT))
        .get()
        .extracting(UserAccount::invitationStatus)
        .isEqualTo(InvitationStatus.PENDING);
    assertThat(accounts.saveCount()).isZero();
    assertThat(auditLog.events()).isEmpty();
  }

  record PortCall(UUID personId, PersonProfileUpdate update) {}
}
