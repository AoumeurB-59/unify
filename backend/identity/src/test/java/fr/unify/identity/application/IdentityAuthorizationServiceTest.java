package fr.unify.identity.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import fr.unify.identity.domain.AuditActors;
import fr.unify.identity.domain.AuditEventType;
import fr.unify.identity.domain.IdentityPermissions;
import fr.unify.identity.domain.Profile;
import fr.unify.identity.domain.UserAccount;
import fr.unify.shared.application.AccessDeniedException;
import fr.unify.shared.domain.Permission;
import fr.unify.shared.domain.PermissionAction;
import java.util.EnumSet;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class IdentityAuthorizationServiceTest {

  private static final UUID PERSON_ID = UUID.fromString("00000000-0000-0000-0000-000000000020");
  private static final String SUBJECT = "subject-admin";

  private final FakeUserAccountRepository accounts = new FakeUserAccountRepository();
  private final FakePermissionMatrixRepository matrix = new FakePermissionMatrixRepository();
  private Optional<String> subject = Optional.of(SUBJECT);
  private final FakeAuditLogRecorder auditLog = new FakeAuditLogRecorder();
  private final CurrentSubjectPort currentSubject = () -> subject;
  private final AcceptPendingInvitationUseCase acceptPendingInvitation =
      new AcceptPendingInvitationUseCase(accounts, auditLog);
  private final IdentityAuthorizationService service =
      new IdentityAuthorizationService(
          currentSubject, accounts, matrix, auditLog, acceptPendingInvitation);

  @Test
  void allowsWhenOneOfTheProfilesGrantsThePermission() {
    accounts.add(acceptedAccount(Set.of(Profile.ADMINISTRATEUR)));
    matrix.grant(Profile.ADMINISTRATEUR, IdentityPermissions.ACCOUNT_READ);

    assertThatCode(() -> service.require(IdentityPermissions.ACCOUNT_READ))
        .doesNotThrowAnyException();
    assertThat(auditLog.events()).isEmpty();
  }

  @Test
  void unionsPermissionsAcrossCumulativeProfiles() {
    accounts.add(acceptedAccount(EnumSet.of(Profile.INTERVENANT, Profile.PERSONNEL_ADMINISTRATIF)));
    matrix.grant(Profile.INTERVENANT, IdentityPermissions.ACCOUNT_READ);
    matrix.grant(Profile.PERSONNEL_ADMINISTRATIF, IdentityPermissions.ACCOUNT_UPDATE);

    assertThatCode(() -> service.require(IdentityPermissions.ACCOUNT_UPDATE))
        .doesNotThrowAnyException();
  }

  @Test
  void deniesWhenNoProfileGrantsThePermission() {
    accounts.add(acceptedAccount(Set.of(Profile.ELEVE_ADHERENT)));

    assertThatThrownBy(() -> service.require(IdentityPermissions.ACCOUNT_READ))
        .isInstanceOf(AccessDeniedException.class);
    assertThat(auditLog.events())
        .singleElement()
        .satisfies(event -> {
          assertThat(event.actor()).isEqualTo(SUBJECT);
          assertThat(event.eventType()).isEqualTo(AuditEventType.ACCESS_DENIED);
          assertThat(event.personId()).isEqualTo(PERSON_ID);
          assertThat(event.details())
              .containsEntry("reason", "MISSING_PERMISSION")
              .containsEntry("permission", "identity/account/READ");
        });
  }

  @Test
  void deniesWhenPermissionComesFromAnotherModule() {
    accounts.add(acceptedAccount(Set.of(Profile.ADMINISTRATEUR)));
    matrix.grant(Profile.ADMINISTRATEUR, IdentityPermissions.ACCOUNT_READ);
    Permission personRead = new Permission("person", "person", PermissionAction.READ);

    assertThatThrownBy(() -> service.require(personRead)).isInstanceOf(AccessDeniedException.class);
  }

  @Test
  void deniesWhenNoSubjectIsAuthenticated() {
    subject = Optional.empty();

    assertThatThrownBy(() -> service.require(IdentityPermissions.ACCOUNT_READ))
        .isInstanceOf(AccessDeniedException.class);
    assertThat(auditLog.events())
        .singleElement()
        .satisfies(event -> {
          assertThat(event.actor()).isEqualTo(AuditActors.ANONYMOUS);
          assertThat(event.personId()).isNull();
          assertThat(event.details()).containsEntry("reason", "UNAUTHENTICATED");
        });
  }

  @Test
  void deniesWhenSubjectHasNoAccount() {
    subject = Optional.of("subject-inconnu");

    assertThatThrownBy(() -> service.require(IdentityPermissions.ACCOUNT_READ))
        .isInstanceOf(AccessDeniedException.class);
    assertThat(auditLog.events())
        .singleElement()
        .satisfies(event -> {
          assertThat(event.actor()).isEqualTo("subject-inconnu");
          assertThat(event.personId()).isNull();
          assertThat(event.details()).containsEntry("reason", "NO_ACCOUNT");
        });
  }

  @Test
  void deniesDisabledAccountEvenWhenPermissionIsGranted() {
    UserAccount disabled =
        UserAccount.reconstitute(
            UUID.randomUUID(),
            PERSON_ID,
            SUBJECT,
            fr.unify.identity.domain.AccountStatus.DISABLED,
            fr.unify.identity.domain.InvitationStatus.ACCEPTED,
            java.time.Instant.parse("2026-01-15T10:15:30Z"),
            Set.of(Profile.ADMINISTRATEUR));
    accounts.add(disabled);
    matrix.grant(Profile.ADMINISTRATEUR, IdentityPermissions.ACCOUNT_READ);

    assertThatThrownBy(() -> service.require(IdentityPermissions.ACCOUNT_READ))
        .isInstanceOf(AccessDeniedException.class);
    assertThat(auditLog.events())
        .singleElement()
        .satisfies(event -> {
          assertThat(event.actor()).isEqualTo(SUBJECT);
          assertThat(event.personId()).isEqualTo(PERSON_ID);
          assertThat(event.details()).containsEntry("reason", "ACCOUNT_DISABLED");
        });
  }

  @Test
  void rejectsNullPermission() {
    assertThatThrownBy(() -> service.require(null)).isInstanceOf(NullPointerException.class);
  }

  @Test
  void acceptsPendingInvitationOnFirstAuthorizedAccessAndAuditsIt() {
    accounts.add(UserAccount.create(PERSON_ID, SUBJECT, Set.of(Profile.ADMINISTRATEUR)));
    matrix.grant(Profile.ADMINISTRATEUR, IdentityPermissions.ACCOUNT_READ);

    service.require(IdentityPermissions.ACCOUNT_READ);

    assertThat(accounts.findBySubject(SUBJECT))
        .get()
        .extracting(UserAccount::invitationStatus)
        .isEqualTo(fr.unify.identity.domain.InvitationStatus.ACCEPTED);
    assertThat(auditLog.events())
        .singleElement()
        .satisfies(event -> {
          assertThat(event.actor()).isEqualTo(SUBJECT);
          assertThat(event.eventType()).isEqualTo(AuditEventType.INVITATION_ACCEPTED);
          assertThat(event.personId()).isEqualTo(PERSON_ID);
          assertThat(event.details()).containsEntry("profiles", "ADMINISTRATEUR,ELEVE_ADHERENT");
        });
  }

  @Test
  void doesNotAcceptPendingInvitationOfDisabledAccount() {
    UserAccount disabled =
        UserAccount.reconstitute(
            UUID.randomUUID(),
            PERSON_ID,
            SUBJECT,
            fr.unify.identity.domain.AccountStatus.DISABLED,
            fr.unify.identity.domain.InvitationStatus.PENDING,
            java.time.Instant.parse("2026-01-15T10:15:30Z"),
            Set.of(Profile.ADMINISTRATEUR));
    accounts.add(disabled);
    matrix.grant(Profile.ADMINISTRATEUR, IdentityPermissions.ACCOUNT_READ);

    assertThatThrownBy(() -> service.require(IdentityPermissions.ACCOUNT_READ))
        .isInstanceOf(AccessDeniedException.class);
    assertThat(accounts.findBySubject(SUBJECT))
        .get()
        .extracting(UserAccount::invitationStatus)
        .isEqualTo(fr.unify.identity.domain.InvitationStatus.PENDING);
  }

  private static UserAccount acceptedAccount(Set<Profile> profiles) {
    return UserAccount.create(PERSON_ID, SUBJECT, profiles).acceptInvitation();
  }
}
