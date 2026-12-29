package fr.unify.identity.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import fr.unify.identity.domain.AuditEventType;
import fr.unify.identity.domain.IdentityPermissions;
import fr.unify.identity.domain.InvitationStatus;
import fr.unify.identity.domain.Profile;
import fr.unify.identity.domain.UserAccount;
import fr.unify.shared.application.AccessDeniedException;
import fr.unify.shared.application.AuthorizationPort;
import fr.unify.shared.domain.Permission;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class InviteUserAccountUseCaseTest {

  private static final UUID PERSON_ID = UUID.fromString("00000000-0000-0000-0000-000000000090");
  private static final String ADMIN_SUBJECT = "subject-admin";
  private static final LocalDate BIRTH_DATE = LocalDate.of(1990, 5, 12);
  private static final PersonSummary PERSON =
      new PersonSummary(PERSON_ID, "Dupont", "Marie", BIRTH_DATE, "marie.dupont@example.test");

  private final FakeUserAccountRepository accounts = new FakeUserAccountRepository();
  private final FakeProfileRepository profiles = FakeProfileRepository.withBuiltIns();
  private final FakeIdentityProvider identityProvider = new FakeIdentityProvider();
  private final FakeAuditLogRecorder auditLog = new FakeAuditLogRecorder();
  private final Map<UUID, PersonSummary> persons = new HashMap<>();
  private final List<Permission> requiredPermissions = new ArrayList<>();
  private final InviteUserAccountUseCase useCase =
      new InviteUserAccountUseCase(
          accounts,
          profiles,
          personId -> Optional.ofNullable(persons.get(personId)),
          identityProvider,
          requiredPermissions::add,
          () -> Optional.of(ADMIN_SUBJECT),
          auditLog);

  @Test
  void invitesPersonWithCumulativeProfilesAndSelfServiceProfile() {
    persons.put(PERSON_ID, PERSON);

    UserAccount invited = useCase.invite(PERSON_ID, Set.of(Profile.INTERVENANT));

    assertThat(invited.personId()).isEqualTo(PERSON_ID);
    assertThat(invited.subject()).isEqualTo("subject-created");
    assertThat(invited.invitationStatus()).isEqualTo(InvitationStatus.PENDING);
    assertThat(invited.profiles()).containsExactly(Profile.INTERVENANT, Profile.ELEVE_ADHERENT);
    assertThat(accounts.findBySubject("subject-created")).isPresent();
    assertThat(identityProvider.createdUsers())
        .containsExactly(new IdentityProviderUser("marie.dupont@example.test", "Marie", "Dupont"));
    assertThat(identityProvider.activationSubjects()).containsExactly("subject-created");
    assertThat(auditLog.events())
        .hasSize(2)
        .satisfies(events -> {
          assertThat(events.get(0).eventType()).isEqualTo(AuditEventType.ACCOUNT_CREATED);
          assertThat(events.get(0).actor()).isEqualTo(ADMIN_SUBJECT);
          assertThat(events.get(0).personId()).isEqualTo(PERSON_ID);
          assertThat(events.get(0).details())
              .containsEntry("profiles", "INTERVENANT,ELEVE_ADHERENT");
          assertThat(events.get(1).eventType()).isEqualTo(AuditEventType.INVITATION_SENT);
          assertThat(events.get(1).actor()).isEqualTo(ADMIN_SUBJECT);
          assertThat(events.get(1).personId()).isEqualTo(PERSON_ID);
          assertThat(events.get(1).details())
              .containsEntry("profiles", "INTERVENANT,ELEVE_ADHERENT");
        });
  }

  @Test
  void requiresAccountCreatePermissionBeforeAnyProviderCall() {
    persons.put(PERSON_ID, PERSON);

    useCase.invite(PERSON_ID, Set.of(Profile.INTERVENANT));

    assertThat(requiredPermissions).containsExactly(IdentityPermissions.ACCOUNT_CREATE);
  }

  @Test
  void refusesWhenPermissionIsDeniedWithoutCallingKeycloakOrSaving() {
    persons.put(PERSON_ID, PERSON);
    AuthorizationPort denying =
        permission -> {
          throw new AccessDeniedException("refus");
        };
    InviteUserAccountUseCase denied =
        new InviteUserAccountUseCase(
            accounts,
            profiles,
            personId -> Optional.of(PERSON),
            identityProvider,
            denying,
            () -> Optional.of(ADMIN_SUBJECT),
            auditLog);

    assertThatThrownBy(() -> denied.invite(PERSON_ID, Set.of(Profile.INTERVENANT)))
        .isInstanceOf(AccessDeniedException.class);
    assertThat(identityProvider.createdUsers()).isEmpty();
    assertThat(identityProvider.activationSubjects()).isEmpty();
    assertThat(accounts.saveCount()).isZero();
    assertThat(auditLog.events()).isEmpty();
  }

  @Test
  void rejectsEmptyProfileSelection() {
    persons.put(PERSON_ID, PERSON);

    assertThatThrownBy(() -> useCase.invite(PERSON_ID, Set.of()))
        .isInstanceOf(InvitationValidationException.class)
        .satisfies(exception -> {
          InvitationValidationException validation = (InvitationValidationException) exception;
          assertThat(validation.errors())
              .containsExactly(new InvitationFieldError("profiles", "REQUIRED"));
        });
    assertThat(identityProvider.createdUsers()).isEmpty();
    assertThat(accounts.saveCount()).isZero();
  }

  @Test
  void rejectsMissingProfileSelection() {
    persons.put(PERSON_ID, PERSON);

    assertThatThrownBy(() -> useCase.invite(PERSON_ID, null))
        .isInstanceOf(InvitationValidationException.class)
        .satisfies(exception -> {
          InvitationValidationException validation = (InvitationValidationException) exception;
          assertThat(validation.errors())
              .containsExactly(new InvitationFieldError("profiles", "REQUIRED"));
        });
    assertThat(accounts.saveCount()).isZero();
  }

  @Test
  void rejectsNullProfileEntry() {
    persons.put(PERSON_ID, PERSON);

    assertThatThrownBy(
            () -> useCase.invite(PERSON_ID, java.util.Arrays.asList(Profile.INTERVENANT, null)))
        .isInstanceOf(InvitationValidationException.class)
        .satisfies(exception -> {
          InvitationValidationException validation = (InvitationValidationException) exception;
          assertThat(validation.errors())
              .containsExactly(new InvitationFieldError("profiles", "INVALID_PROFILE"));
        });
    assertThat(accounts.saveCount()).isZero();
  }

  @Test
  void failsWhenNoSubjectIsAuthenticatedAfterAuthorization() {
    persons.put(PERSON_ID, PERSON);
    InviteUserAccountUseCase anonymous =
        new InviteUserAccountUseCase(
            accounts,
            profiles,
            personId -> Optional.of(PERSON),
            identityProvider,
            permission -> {},
            Optional::empty,
            auditLog);

    assertThatThrownBy(() -> anonymous.invite(PERSON_ID, Set.of(Profile.INTERVENANT)))
        .isInstanceOf(IllegalStateException.class);
    assertThat(auditLog.events()).isEmpty();
  }

  @Test
  void refusesInvitationWhenPersonDoesNotExist() {
    assertThatThrownBy(() -> useCase.invite(PERSON_ID, Set.of(Profile.INTERVENANT)))
        .isInstanceOf(PersonNotFoundException.class);
    assertThat(identityProvider.createdUsers()).isEmpty();
    assertThat(accounts.saveCount()).isZero();
  }

  @Test
  void refusesSecondInvitationWhenPersonAlreadyHasAnAccount() {
    persons.put(PERSON_ID, PERSON);
    accounts.add(UserAccount.create(PERSON_ID, "subject-existing", Set.of(Profile.INTERVENANT)));

    assertThatThrownBy(() -> useCase.invite(PERSON_ID, Set.of(Profile.PARENT_RESPONSABLE_LEGAL)))
        .isInstanceOf(UserAccountAlreadyExistsForPersonException.class);
    assertThat(identityProvider.createdUsers()).isEmpty();
    assertThat(identityProvider.activationSubjects()).isEmpty();
    assertThat(accounts.saveCount()).isZero();
  }

  @Test
  void requiresMfaForPrivilegedProfiles() {
    persons.put(PERSON_ID, PERSON);

    useCase.invite(PERSON_ID, Set.of(Profile.PERSONNEL_ADMINISTRATIF));

    assertThat(identityProvider.mfaSubjects()).containsExactly("subject-created");
  }

  @Test
  void doesNotImposeMfaForNonPrivilegedProfiles() {
    persons.put(PERSON_ID, PERSON);

    useCase.invite(PERSON_ID, Set.of(Profile.INTERVENANT, Profile.PARENT_RESPONSABLE_LEGAL));

    assertThat(identityProvider.mfaSubjects()).isEmpty();
    assertThat(identityProvider.activationSubjects()).containsExactly("subject-created");
  }

  @Test
  void reusesExistingKeycloakUserFoundByEmail() {
    persons.put(PERSON_ID, PERSON);
    identityProvider.existingSubject(Optional.of("subject-existing-keycloak"));

    UserAccount invited = useCase.invite(PERSON_ID, Set.of(Profile.INTERVENANT));

    assertThat(invited.subject()).isEqualTo("subject-existing-keycloak");
    assertThat(identityProvider.createdUsers()).isEmpty();
    assertThat(identityProvider.activationSubjects()).containsExactly("subject-existing-keycloak");
  }

  @Test
  void refusesWhenKeycloakSubjectIsAlreadyLinkedToAnotherAccount() {
    persons.put(PERSON_ID, PERSON);
    accounts.add(
        UserAccount.create(
            UUID.fromString("00000000-0000-0000-0000-000000000091"),
            "subject-created",
            Set.of(Profile.INTERVENANT)));

    assertThatThrownBy(() -> useCase.invite(PERSON_ID, Set.of(Profile.INTERVENANT)))
        .isInstanceOf(AccountSubjectConflictException.class);
    assertThat(identityProvider.activationSubjects()).isEmpty();
    assertThat(accounts.saveCount()).isZero();
    assertThat(auditLog.events()).isEmpty();
  }

  @Test
  void leavesNoAccountWhenActivationEmailFails() {
    persons.put(PERSON_ID, PERSON);
    identityProvider.failActivation(true);

    assertThatThrownBy(() -> useCase.invite(PERSON_ID, Set.of(Profile.INTERVENANT)))
        .isInstanceOf(IdentityProviderException.class)
        .hasMessageContaining("SMTP");
    assertThat(accounts.findBySubject("subject-created")).isEmpty();
    assertThat(accounts.saveCount()).isZero();
    assertThat(auditLog.events()).isEmpty();
  }
}
