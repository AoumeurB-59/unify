package fr.unify.identity.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import fr.unify.shared.domain.Permission;
import fr.unify.shared.domain.PermissionAction;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class PermissionMatrixChangeTest {

  private static final UUID ID = UUID.fromString("00000000-0000-0000-0000-000000000801");
  private static final Instant OCCURRED_AT = Instant.parse("2026-12-21T10:15:30.123456Z");
  private static final Permission PERSON_READ =
      new Permission("person", "person", PermissionAction.READ);

  @Test
  void createsGrantChangeWithSequenceZeroBeforePersistence() {
    PermissionMatrixChange change = create(false, true);

    assertThat(change.id()).isEqualTo(ID);
    assertThat(change.sequence()).isZero();
    assertThat(change.occurredAt()).isEqualTo(OCCURRED_AT);
    assertThat(change.actor()).isEqualTo("subject-admin");
    assertThat(change.personPseudonym()).isEqualTo("psn-1");
    assertThat(change.profile()).isEqualTo(Profile.INTERVENANT);
    assertThat(change.permission()).isEqualTo(PERSON_READ);
    assertThat(change.grantedBefore()).isFalse();
    assertThat(change.grantedAfter()).isTrue();
  }

  @Test
  void createsRevokeChangeAndAssignsSequence() {
    PermissionMatrixChange change = create(true, false).withSequence(7L);

    assertThat(change.sequence()).isEqualTo(7L);
    assertThat(change.grantedBefore()).isTrue();
    assertThat(change.grantedAfter()).isFalse();
    assertThat(change.id()).isEqualTo(ID);
  }

  @Test
  void reconstitutesAStoredChange() {
    PermissionMatrixChange change =
        PermissionMatrixChange.reconstitute(
            ID,
            3L,
            OCCURRED_AT,
            "subject-admin",
            "psn-1",
            Profile.PARENT_RESPONSABLE_LEGAL,
            PERSON_READ,
            false,
            true);

    assertThat(change.sequence()).isEqualTo(3L);
    assertThat(change.profile()).isEqualTo(Profile.PARENT_RESPONSABLE_LEGAL);
  }

  @Test
  void rejectsAChangeThatDoesNotAlterTheGrantState() {
    assertThatThrownBy(() ->
            PermissionMatrixChange.create(
                ID,
                OCCURRED_AT,
                "subject-admin",
                "psn-1",
                Profile.INTERVENANT,
                PERSON_READ,
                true,
                true))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("état");
    assertThatThrownBy(() ->
            PermissionMatrixChange.create(
                ID,
                OCCURRED_AT,
                "subject-admin",
                "psn-1",
                Profile.INTERVENANT,
                PERSON_READ,
                false,
                false))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("état");
  }

  @Test
  void rejectsMissingMandatoryFields() {
    assertThatThrownBy(
            () -> create(null, "subject-admin", "psn-1", Profile.INTERVENANT, PERSON_READ))
        .isInstanceOf(NullPointerException.class);
    assertThatThrownBy(() -> create(ID, " ", "psn-1", Profile.INTERVENANT, PERSON_READ))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("actor");
    assertThatThrownBy(() -> create(ID, "subject-admin", " ", Profile.INTERVENANT, PERSON_READ))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("personPseudonym");
    assertThatThrownBy(() -> create(ID, "subject-admin", "psn-1", null, PERSON_READ))
        .isInstanceOf(NullPointerException.class);
    assertThatThrownBy(() -> create(ID, "subject-admin", "psn-1", Profile.INTERVENANT, null))
        .isInstanceOf(NullPointerException.class);
  }

  private static PermissionMatrixChange create(boolean grantedBefore, boolean grantedAfter) {
    return create(
        ID,
        "subject-admin",
        "psn-1",
        Profile.INTERVENANT,
        PERSON_READ,
        grantedBefore,
        grantedAfter);
  }

  private static PermissionMatrixChange create(
      UUID id, String actor, String personPseudonym, Profile profile, Permission permission) {
    return create(id, actor, personPseudonym, profile, permission, false, true);
  }

  private static PermissionMatrixChange create(
      UUID id,
      String actor,
      String personPseudonym,
      Profile profile,
      Permission permission,
      boolean grantedBefore,
      boolean grantedAfter) {
    return PermissionMatrixChange.create(
        id, OCCURRED_AT, actor, personPseudonym, profile, permission, grantedBefore, grantedAfter);
  }
}
