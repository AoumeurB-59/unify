package fr.unify.identity.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import fr.unify.identity.domain.AuditEventType;
import fr.unify.identity.domain.IdentityPermissions;
import fr.unify.identity.domain.Profile;
import fr.unify.identity.domain.UserAccount;
import fr.unify.shared.application.AccessDeniedException;
import fr.unify.shared.application.AuthorizationPort;
import fr.unify.shared.domain.Permission;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class AssignProfileUseCaseTest {

  private static final UUID PERSON_ID = UUID.fromString("00000000-0000-0000-0000-000000000110");
  private static final UUID MISSING_PERSON_ID =
      UUID.fromString("00000000-0000-0000-0000-000000000111");
  private static final String ADMIN_SUBJECT = "subject-admin";
  private static final String ACCOUNT_SUBJECT = "subject-account";

  private final FakeUserAccountRepository accounts = new FakeUserAccountRepository();
  private final FakeProfileRepository profiles = FakeProfileRepository.withBuiltIns();
  private final FakeIdentityProvider identityProvider = new FakeIdentityProvider();
  private final FakeAuditLogRecorder auditLog = new FakeAuditLogRecorder();
  private final List<Permission> requiredPermissions = new ArrayList<>();
  private final AssignProfileUseCase useCase =
      new AssignProfileUseCase(
          accounts,
          profiles,
          identityProvider,
          requiredPermissions::add,
          () -> Optional.of(ADMIN_SUBJECT),
          auditLog);

  @BeforeEach
  void setUp() {
    accounts.add(
        UserAccount.create(PERSON_ID, ACCOUNT_SUBJECT, Set.of(Profile.INTERVENANT))
            .acceptInvitation());
  }

  @Test
  void assignsAdditionalProfileAndAuditsTheChange() {
    UserAccount updated = useCase.assign(PERSON_ID, Profile.PARENT_RESPONSABLE_LEGAL);

    assertThat(requiredPermissions).containsExactly(IdentityPermissions.ACCOUNT_UPDATE);
    assertThat(updated.profiles())
        .containsExactly(
            Profile.INTERVENANT, Profile.ELEVE_ADHERENT, Profile.PARENT_RESPONSABLE_LEGAL);
    assertThat(accounts.findByPersonId(PERSON_ID))
        .get()
        .extracting(UserAccount::profiles)
        .isEqualTo(updated.profiles());
    assertThat(accounts.saveCount()).isEqualTo(1);
    assertThat(identityProvider.mfaSubjects()).isEmpty();
    assertThat(identityProvider.revokedSubjects()).isEmpty();
    assertThat(auditLog.events())
        .singleElement()
        .satisfies(event -> {
          assertThat(event.actor()).isEqualTo(ADMIN_SUBJECT);
          assertThat(event.eventType()).isEqualTo(AuditEventType.ACCOUNT_PROFILES_CHANGED);
          assertThat(event.personId()).isEqualTo(PERSON_ID);
          assertThat(event.details())
              .containsEntry("profile", "PARENT_RESPONSABLE_LEGAL")
              .containsEntry("change", "ASSIGNED")
              .containsEntry("before", "INTERVENANT,ELEVE_ADHERENT")
              .containsEntry("after", "INTERVENANT,ELEVE_ADHERENT,PARENT_RESPONSABLE_LEGAL");
        });
  }

  @Test
  void requiresMandatoryMfaAndRevokesSessionsWhenAssigningPrivilegedProfile() {
    useCase.assign(PERSON_ID, Profile.PERSONNEL_ADMINISTRATIF);

    assertThat(identityProvider.mfaSubjects()).containsExactly(ACCOUNT_SUBJECT);
    assertThat(identityProvider.revokedSubjects()).containsExactly(ACCOUNT_SUBJECT);
    assertThat(auditLog.events()).hasSize(1);
  }

  @Test
  void ensuresMfaForAlreadyPrivilegedAccountWithoutRevokingSessions() {
    UUID otherPersonId = UUID.fromString("00000000-0000-0000-0000-000000000113");
    accounts.add(
        UserAccount.create(otherPersonId, "subject-admin-already", Set.of(Profile.ADMINISTRATEUR))
            .acceptInvitation());

    useCase.assign(otherPersonId, Profile.INTERVENANT);

    assertThat(identityProvider.mfaSubjects()).containsExactly("subject-admin-already");
    assertThat(identityProvider.revokedSubjects()).isEmpty();
  }

  @Test
  void leavesAccountUnchangedWhenMfaRequirementFails() {
    identityProvider.failKeycloak(true);

    assertThatThrownBy(() -> useCase.assign(PERSON_ID, Profile.ADMINISTRATEUR))
        .isInstanceOf(IdentityProviderException.class);
    assertThat(accounts.findByPersonId(PERSON_ID))
        .get()
        .extracting(UserAccount::profiles)
        .isEqualTo(Set.of(Profile.INTERVENANT, Profile.ELEVE_ADHERENT));
    assertThat(accounts.saveCount()).isZero();
    assertThat(identityProvider.revokedSubjects()).isEmpty();
    assertThat(auditLog.events()).isEmpty();
  }

  @Test
  void refusesProfileAlreadyAssigned() {
    assertThatThrownBy(() -> useCase.assign(PERSON_ID, Profile.INTERVENANT))
        .isInstanceOf(ProfileAlreadyAssignedException.class)
        .hasMessageContaining("INTERVENANT");
    assertThatThrownBy(() -> useCase.assign(PERSON_ID, Profile.ELEVE_ADHERENT))
        .isInstanceOf(ProfileAlreadyAssignedException.class);
    assertThat(accounts.saveCount()).isZero();
    assertThat(auditLog.events()).isEmpty();
  }

  @Test
  void rejectsMissingProfile() {
    assertThatThrownBy(() -> useCase.assign(PERSON_ID, null))
        .isInstanceOf(AccountValidationException.class)
        .satisfies(exception -> {
          AccountValidationException validation = (AccountValidationException) exception;
          assertThat(validation.errors())
              .containsExactly(new AccountFieldError("profile", "REQUIRED"));
        });
    assertThat(accounts.saveCount()).isZero();
    assertThat(auditLog.events()).isEmpty();
  }

  @Test
  void refusesWhenAccountDoesNotExist() {
    assertThatThrownBy(() -> useCase.assign(MISSING_PERSON_ID, Profile.INTERVENANT))
        .isInstanceOf(AccountNotFoundException.class);
    assertThat(accounts.saveCount()).isZero();
  }

  @Test
  void refusesWhenPermissionIsDeniedWithoutCallingKeycloakOrSaving() {
    AuthorizationPort denying =
        permission -> {
          throw new AccessDeniedException("refus");
        };
    AssignProfileUseCase denied =
        new AssignProfileUseCase(
            accounts,
            profiles,
            identityProvider,
            denying,
            () -> Optional.of(ADMIN_SUBJECT),
            auditLog);

    assertThatThrownBy(() -> denied.assign(PERSON_ID, Profile.ADMINISTRATEUR))
        .isInstanceOf(AccessDeniedException.class);
    assertThat(identityProvider.mfaSubjects()).isEmpty();
    assertThat(accounts.saveCount()).isZero();
    assertThat(auditLog.events()).isEmpty();
  }

  @Test
  void refusesWhenNoActorIsAuthenticatedAfterAuthorization() {
    AssignProfileUseCase anonymous =
        new AssignProfileUseCase(
            accounts, profiles, identityProvider, permission -> {}, Optional::empty, auditLog);

    assertThatThrownBy(() -> anonymous.assign(PERSON_ID, Profile.PARENT_RESPONSABLE_LEGAL))
        .isInstanceOf(IllegalStateException.class);
    assertThat(accounts.saveCount()).isZero();
  }
}
