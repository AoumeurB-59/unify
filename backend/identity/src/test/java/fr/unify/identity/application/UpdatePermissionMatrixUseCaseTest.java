package fr.unify.identity.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import fr.unify.identity.domain.AuditEventType;
import fr.unify.identity.domain.IdentityPermissions;
import fr.unify.identity.domain.Profile;
import fr.unify.identity.domain.UserAccount;
import fr.unify.shared.application.AccessDeniedException;
import fr.unify.shared.domain.Permission;
import fr.unify.shared.domain.PermissionAction;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class UpdatePermissionMatrixUseCaseTest {

  private static final UUID PERSON_ID = UUID.fromString("00000000-0000-0000-0000-000000000810");
  private static final String SUBJECT = "subject-admin";
  private static final Instant NOW = Instant.parse("2026-12-21T10:15:30.123456789Z");
  private static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);
  private static final Permission PERSON_READ =
      new Permission("person", "person", PermissionAction.READ);
  private static final Permission PERSON_CREATE =
      new Permission("person", "person", PermissionAction.CREATE);

  private final FakePermissionMatrixRepository matrix = new FakePermissionMatrixRepository();
  private final FakePermissionMatrixChangeRepository changes =
      new FakePermissionMatrixChangeRepository();
  private final FakeProfileRepository profiles = FakeProfileRepository.withBuiltIns();
  private final FakeUserAccountRepository accounts = new FakeUserAccountRepository();
  private final FakeAuditLogRecorder auditLog = new FakeAuditLogRecorder();
  private final List<Permission> requiredPermissions = new ArrayList<>();
  private boolean authorized = true;
  private Optional<String> subject = Optional.of(SUBJECT);
  private final PermissionCatalogPort catalog =
      () -> Set.of(PERSON_READ, PERSON_CREATE, IdentityPermissions.ACCOUNT_READ);
  private UpdatePermissionMatrixUseCase useCase;

  @BeforeEach
  void setUp() {
    accounts.add(UserAccount.create(PERSON_ID, SUBJECT, Set.of(Profile.ADMINISTRATEUR)));
    useCase =
        new UpdatePermissionMatrixUseCase(
            matrix,
            changes,
            profiles,
            catalog,
            permission -> {
              requiredPermissions.add(permission);
              if (!authorized) {
                throw new AccessDeniedException("refus");
              }
            },
            () -> subject,
            accounts,
            personId -> "psn-" + personId,
            auditLog,
            CLOCK);
  }

  @Test
  void requiresPermissionMatrixUpdatePermissionBeforeReadingOrWriting() {
    authorized = false;

    assertThatThrownBy(
            () -> useCase.grant(Profile.INTERVENANT, "person", "person", PermissionAction.READ))
        .isInstanceOf(AccessDeniedException.class);
    assertThatThrownBy(
            () -> useCase.revoke(Profile.INTERVENANT, "person", "person", PermissionAction.READ))
        .isInstanceOf(AccessDeniedException.class);
    assertThat(requiredPermissions)
        .containsExactly(
            IdentityPermissions.PERMISSION_MATRIX_UPDATE,
            IdentityPermissions.PERMISSION_MATRIX_UPDATE);
    assertThat(matrix.operations()).isEmpty();
    assertThat(changes.changes()).isEmpty();
    assertThat(auditLog.events()).isEmpty();
  }

  @Test
  void grantsCatalogPermissionAndRecordsHistoryAndAudit() {
    ProfilePermissionsView view =
        useCase.grant(Profile.INTERVENANT, "person", "person", PermissionAction.READ);

    assertThat(view.profile()).isEqualTo(Profile.INTERVENANT);
    assertThat(view.permissions()).containsExactly(PERSON_READ);
    assertThat(view.effectivePermissions()).containsExactly(PERSON_READ);
    assertThat(matrix.operations()).containsExactly("add:INTERVENANT:person/person/READ");
    assertThat(changes.changes())
        .singleElement()
        .satisfies(change -> {
          assertThat(change.sequence()).isEqualTo(1L);
          assertThat(change.occurredAt()).isEqualTo(Instant.parse("2026-12-21T10:15:30.123456Z"));
          assertThat(change.actor()).isEqualTo(SUBJECT);
          assertThat(change.personPseudonym()).isEqualTo("psn-" + PERSON_ID);
          assertThat(change.profile()).isEqualTo(Profile.INTERVENANT);
          assertThat(change.permission()).isEqualTo(PERSON_READ);
          assertThat(change.grantedBefore()).isFalse();
          assertThat(change.grantedAfter()).isTrue();
        });
    assertThat(auditLog.events())
        .singleElement()
        .satisfies(event -> {
          assertThat(event.actor()).isEqualTo(SUBJECT);
          assertThat(event.eventType()).isEqualTo(AuditEventType.PERMISSION_MATRIX_UPDATED);
          assertThat(event.personId()).isEqualTo(PERSON_ID);
          assertThat(event.details())
              .containsEntry("profile", "INTERVENANT")
              .containsEntry("permission", "person/person/READ")
              .containsEntry("change", "GRANTED")
              .containsEntry("before", "false")
              .containsEntry("after", "true");
        });
  }

  @Test
  void revokesRemovablePermissionAndRecordsHistoryAndAudit() {
    matrix.grant(Profile.ADMINISTRATEUR, PERSON_READ, PERSON_CREATE);

    ProfilePermissionsView view =
        useCase.revoke(Profile.ADMINISTRATEUR, "person", "person", PermissionAction.CREATE);

    assertThat(view.permissions()).containsExactly(PERSON_READ);
    assertThat(view.effectivePermissions()).containsExactly(PERSON_READ);
    assertThat(matrix.operations()).containsExactly("remove:ADMINISTRATEUR:person/person/CREATE");
    assertThat(changes.changes())
        .singleElement()
        .satisfies(change -> {
          assertThat(change.permission()).isEqualTo(PERSON_CREATE);
          assertThat(change.grantedBefore()).isTrue();
          assertThat(change.grantedAfter()).isFalse();
        });
    assertThat(auditLog.events())
        .singleElement()
        .satisfies(event -> {
          assertThat(event.eventType()).isEqualTo(AuditEventType.PERMISSION_MATRIX_UPDATED);
          assertThat(event.details())
              .containsEntry("profile", "ADMINISTRATEUR")
              .containsEntry("permission", "person/person/CREATE")
              .containsEntry("change", "REVOKED")
              .containsEntry("before", "true")
              .containsEntry("after", "false");
        });
  }

  @Test
  void rejectsPermissionOutsideCatalogWithoutAnyChange() {
    assertThatThrownBy(
            () -> useCase.grant(Profile.INTERVENANT, "person", "person", PermissionAction.DELETE))
        .isInstanceOf(UnknownPermissionException.class);
    assertThatThrownBy(
            () -> useCase.revoke(Profile.ADMINISTRATEUR, "inconnu", "x", PermissionAction.READ))
        .isInstanceOf(UnknownPermissionException.class);
    assertThatThrownBy(
            () -> useCase.grant(Profile.INTERVENANT, null, "person", PermissionAction.READ))
        .isInstanceOf(UnknownPermissionException.class);
    assertThatThrownBy(() -> useCase.grant(Profile.INTERVENANT, "person", "person", null))
        .isInstanceOf(UnknownPermissionException.class);
    assertThat(matrix.operations()).isEmpty();
    assertThat(changes.changes()).isEmpty();
    assertThat(auditLog.events()).isEmpty();
  }

  @Test
  void refusesRemovingIdentityModulePermission() {
    matrix.grant(Profile.ADMINISTRATEUR, IdentityPermissions.ACCOUNT_READ);

    assertThatThrownBy(() ->
            useCase.revoke(Profile.ADMINISTRATEUR, "identity", "account", PermissionAction.READ))
        .isInstanceOf(ProtectedPermissionException.class);
    assertThat(matrix.operations()).isEmpty();
    assertThat(changes.changes()).isEmpty();
    assertThat(auditLog.events()).isEmpty();
  }

  @Test
  void refusesGrantingAlreadyGrantedPermissionAndRevokingAbsentPermission() {
    matrix.grant(Profile.INTERVENANT, PERSON_READ);

    assertThatThrownBy(
            () -> useCase.grant(Profile.INTERVENANT, "person", "person", PermissionAction.READ))
        .isInstanceOf(PermissionAlreadyGrantedException.class);
    assertThatThrownBy(
            () -> useCase.revoke(Profile.INTERVENANT, "person", "person", PermissionAction.CREATE))
        .isInstanceOf(PermissionNotGrantedException.class);
    assertThat(matrix.operations()).isEmpty();
    assertThat(changes.changes()).isEmpty();
    assertThat(auditLog.events()).isEmpty();
  }

  @Test
  void rejectsNullProfile() {
    assertThatThrownBy(() -> useCase.grant(null, "person", "person", PermissionAction.READ))
        .isInstanceOf(NullPointerException.class);
  }

  @Test
  void rejectsMissingSubjectOrAccountAfterAuthorization() {
    subject = Optional.empty();
    assertThatThrownBy(
            () -> useCase.grant(Profile.INTERVENANT, "person", "person", PermissionAction.READ))
        .isInstanceOf(IllegalStateException.class);
    subject = Optional.of("subject-inconnu");
    assertThatThrownBy(
            () -> useCase.grant(Profile.INTERVENANT, "person", "person", PermissionAction.READ))
        .isInstanceOf(IllegalStateException.class);
  }
}
