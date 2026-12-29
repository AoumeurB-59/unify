package fr.unify.identity.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import fr.unify.identity.domain.AccountStatus;
import fr.unify.identity.domain.EmailChangeChannel;
import fr.unify.identity.domain.EmailChangeRequest;
import fr.unify.identity.domain.InvitationStatus;
import fr.unify.identity.domain.Profile;
import fr.unify.identity.domain.UserAccount;
import fr.unify.shared.application.AccessDeniedException;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class GetMyProfileUseCaseTest {

  private static final UUID PERSON_ID = UUID.fromString("00000000-0000-0000-0000-000000000030");
  private static final String SUBJECT = "subject-eleve";
  private static final LocalDate BIRTH_DATE = LocalDate.of(1990, 5, 12);
  private static final Instant NOW = Instant.parse("2026-12-26T10:00:00Z");

  private final FakeUserAccountRepository accounts = new FakeUserAccountRepository();
  private final FakeProfileRepository profiles = FakeProfileRepository.withBuiltIns();
  private final FakePermissionMatrixRepository permissions = new FakePermissionMatrixRepository();
  private final Map<UUID, PersonSummary> persons = new java.util.HashMap<>();
  private Optional<String> subject = Optional.of(SUBJECT);
  private final CurrentSubjectPort currentSubject = () -> subject;
  private final PersonDirectoryPort personDirectory =
      personId -> Optional.ofNullable(persons.get(personId));
  private final FakeAuditLogRecorder auditLog = new FakeAuditLogRecorder();
  private final FakeEmailChangeRequestRepository emailChanges =
      new FakeEmailChangeRequestRepository();
  private final PendingEmailChangeLookup pendingEmailChanges =
      new PendingEmailChangeLookup(emailChanges, Clock.fixed(NOW, ZoneOffset.UTC));
  private final AcceptPendingInvitationUseCase acceptPendingInvitation =
      new AcceptPendingInvitationUseCase(accounts, auditLog);
  private final GetMyProfileUseCase useCase =
      new GetMyProfileUseCase(
          currentSubject,
          accounts,
          profiles,
          permissions,
          personDirectory,
          auditLog,
          acceptPendingInvitation,
          pendingEmailChanges);

  @Test
  void returnsIdentityEmailAndProfilesOfAuthenticatedAccount() {
    accounts.add(
        UserAccount.create(
            PERSON_ID, SUBJECT, Set.of(Profile.INTERVENANT, Profile.PARENT_RESPONSABLE_LEGAL)));
    persons.put(
        PERSON_ID,
        new PersonSummary(PERSON_ID, "Dupont", "Marie", BIRTH_DATE, "marie.dupont@example.test"));

    MyProfile profile = useCase.get();

    assertThat(profile.personId()).isEqualTo(PERSON_ID);
    assertThat(profile.lastName()).isEqualTo("Dupont");
    assertThat(profile.firstName()).isEqualTo("Marie");
    assertThat(profile.birthDate()).isEqualTo(BIRTH_DATE);
    assertThat(profile.email()).isEqualTo("marie.dupont@example.test");
    assertThat(profile.phone()).isNull();
    assertThat(profile.profiles())
        .containsExactly(
            Profile.INTERVENANT, Profile.ELEVE_ADHERENT, Profile.PARENT_RESPONSABLE_LEGAL);
    assertThat(profile.pendingEmail()).isNull();
    assertThat(profile.pendingEmailExpiresAt()).isNull();
  }

  @Test
  void exposesPendingEmailChangeWhileNotExpiredOnly() {
    accounts.add(UserAccount.create(PERSON_ID, SUBJECT, Set.of(Profile.INTERVENANT)));
    persons.put(
        PERSON_ID,
        new PersonSummary(PERSON_ID, "Dupont", "Marie", BIRTH_DATE, "marie.dupont@example.test"));
    EmailChangeRequest pending =
        EmailChangeRequest.create(
            PERSON_ID,
            "nouvelle.adresse@example.test",
            "ar",
            SUBJECT,
            EmailChangeChannel.SELF_SERVICE,
            NOW.minusSeconds(60));
    emailChanges.add(pending);

    MyProfile profile = useCase.get();

    assertThat(profile.pendingEmail()).isEqualTo("nouvelle.adresse@example.test");
    assertThat(profile.pendingEmailExpiresAt()).isEqualTo(pending.expiresAt());
    assertThat(profile.email()).isEqualTo("marie.dupont@example.test");
  }

  @Test
  void hidesExpiredPendingEmailChange() {
    accounts.add(UserAccount.create(PERSON_ID, SUBJECT, Set.of(Profile.INTERVENANT)));
    persons.put(
        PERSON_ID,
        new PersonSummary(PERSON_ID, "Dupont", "Marie", BIRTH_DATE, "marie.dupont@example.test"));
    emailChanges.add(
        EmailChangeRequest.create(
            PERSON_ID,
            "nouvelle.adresse@example.test",
            null,
            SUBJECT,
            EmailChangeChannel.SELF_SERVICE,
            NOW.minusSeconds(24 * 3600)));

    MyProfile profile = useCase.get();

    assertThat(profile.pendingEmail()).isNull();
    assertThat(profile.pendingEmailExpiresAt()).isNull();
  }

  @Test
  void returnsPhoneOfAuthenticatedAccountPersonWhenProvided() {
    accounts.add(UserAccount.create(PERSON_ID, SUBJECT, Set.of(Profile.INTERVENANT)));
    persons.put(
        PERSON_ID,
        new PersonSummary(
            PERSON_ID,
            "Dupont",
            "Marie",
            BIRTH_DATE,
            "marie.dupont@example.test",
            "+33 6 12 34 56 78"));

    MyProfile profile = useCase.get();

    assertThat(profile.phone()).isEqualTo("+33 6 12 34 56 78");
  }

  @Test
  void throwsWhenNoSubjectIsAuthenticated() {
    subject = Optional.empty();

    assertThatThrownBy(useCase::get).isInstanceOf(AccessDeniedException.class);
    assertThat(auditLog.events())
        .singleElement()
        .satisfies(event -> {
          assertThat(event.actor()).isEqualTo("anonymous");
          assertThat(event.details()).containsEntry("reason", "UNAUTHENTICATED");
        });
  }

  @Test
  void throwsWhenSubjectHasNoAccount() {
    subject = Optional.of("subject-sans-compte");

    assertThatThrownBy(useCase::get).isInstanceOf(AccountNotFoundException.class);
    assertThat(auditLog.events()).isEmpty();
  }

  @Test
  void deniesDisabledAccount() {
    accounts.add(
        UserAccount.reconstitute(
            UUID.randomUUID(),
            PERSON_ID,
            SUBJECT,
            AccountStatus.DISABLED,
            InvitationStatus.ACCEPTED,
            Instant.parse("2026-01-15T10:15:30Z"),
            Set.of(Profile.ELEVE_ADHERENT)));

    assertThatThrownBy(useCase::get).isInstanceOf(AccessDeniedException.class);
    assertThat(auditLog.events())
        .singleElement()
        .satisfies(event -> {
          assertThat(event.actor()).isEqualTo(SUBJECT);
          assertThat(event.personId()).isEqualTo(PERSON_ID);
          assertThat(event.details()).containsEntry("reason", "ACCOUNT_DISABLED");
        });
  }

  @Test
  void failsWhenPersonIsMissingFromDirectory() {
    accounts.add(UserAccount.create(PERSON_ID, SUBJECT, Set.of()));

    assertThatThrownBy(useCase::get).isInstanceOf(IllegalStateException.class);
  }

  @Test
  void acceptsPendingInvitationOnFirstAuthenticatedAccessAndAuditsIt() {
    accounts.add(UserAccount.create(PERSON_ID, SUBJECT, Set.of(Profile.INTERVENANT)));
    persons.put(
        PERSON_ID,
        new PersonSummary(PERSON_ID, "Dupont", "Marie", BIRTH_DATE, "marie.dupont@example.test"));

    useCase.get();

    assertThat(accounts.findBySubject(SUBJECT))
        .get()
        .extracting(UserAccount::invitationStatus)
        .isEqualTo(InvitationStatus.ACCEPTED);
    assertThat(accounts.saveCount()).isEqualTo(1);
    assertThat(auditLog.events())
        .singleElement()
        .satisfies(event -> {
          assertThat(event.actor()).isEqualTo(SUBJECT);
          assertThat(event.eventType())
              .isEqualTo(fr.unify.identity.domain.AuditEventType.INVITATION_ACCEPTED);
          assertThat(event.personId()).isEqualTo(PERSON_ID);
          assertThat(event.details()).containsEntry("profiles", "INTERVENANT,ELEVE_ADHERENT");
        });
  }

  @Test
  void doesNotSaveOrAuditAgainWhenInvitationIsAlreadyAccepted() {
    accounts.add(
        UserAccount.reconstitute(
            UUID.randomUUID(),
            PERSON_ID,
            SUBJECT,
            AccountStatus.ACTIVE,
            InvitationStatus.ACCEPTED,
            Instant.parse("2026-01-15T10:15:30Z"),
            Set.of(Profile.ELEVE_ADHERENT)));
    persons.put(
        PERSON_ID,
        new PersonSummary(PERSON_ID, "Dupont", "Marie", BIRTH_DATE, "marie.dupont@example.test"));

    useCase.get();

    assertThat(accounts.saveCount()).isZero();
    assertThat(auditLog.events()).isEmpty();
  }

  @Test
  void doesNotAcceptInvitationOfDisabledAccount() {
    accounts.add(
        UserAccount.reconstitute(
            UUID.randomUUID(),
            PERSON_ID,
            SUBJECT,
            AccountStatus.DISABLED,
            InvitationStatus.PENDING,
            Instant.parse("2026-01-15T10:15:30Z"),
            Set.of(Profile.ELEVE_ADHERENT)));

    assertThatThrownBy(useCase::get).isInstanceOf(AccessDeniedException.class);
    assertThat(accounts.findBySubject(SUBJECT))
        .get()
        .extracting(UserAccount::invitationStatus)
        .isEqualTo(InvitationStatus.PENDING);
    assertThat(accounts.saveCount()).isZero();
  }
}
