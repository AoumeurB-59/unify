package fr.unify.identity.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import fr.unify.shared.domain.Permission;
import java.time.Instant;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class UserAccountTest {

  private static final UUID PERSON_ID = UUID.fromString("00000000-0000-0000-0000-000000000010");

  @Test
  void createsActiveAccountWithPendingInvitation() {
    UserAccount account = UserAccount.create(PERSON_ID, "  subject-123  ", Set.of());

    assertThat(account.id()).isNotNull();
    assertThat(account.personId()).isEqualTo(PERSON_ID);
    assertThat(account.subject()).isEqualTo("subject-123");
    assertThat(account.status()).isEqualTo(AccountStatus.ACTIVE);
    assertThat(account.isActive()).isTrue();
    assertThat(account.invitationStatus()).isEqualTo(InvitationStatus.PENDING);
    assertThat(account.createdAt()).isNotNull();
  }

  @Test
  void alwaysAttributesSelfServiceProfile() {
    UserAccount account = UserAccount.create(PERSON_ID, "subject-123", Set.of());

    assertThat(account.profiles()).containsExactly(Profile.ELEVE_ADHERENT);
    assertThat(account.hasProfile(Profile.ELEVE_ADHERENT)).isTrue();
    assertThat(account.hasProfile(Profile.ADMINISTRATEUR)).isFalse();
  }

  @Test
  void keepsCumulativeProfilesInAdditionToSelfServiceProfile() {
    UserAccount account =
        UserAccount.create(
            PERSON_ID, "subject-123", EnumSet.of(Profile.ADMINISTRATEUR, Profile.INTERVENANT));

    assertThat(account.profiles())
        .containsExactly(Profile.ADMINISTRATEUR, Profile.INTERVENANT, Profile.ELEVE_ADHERENT);
  }

  @Test
  void profilesAreImmutableAndNotAliasedToInput() {
    List<Profile> requested = new ArrayList<>();
    requested.add(Profile.INTERVENANT);
    UserAccount account = UserAccount.create(PERSON_ID, "subject-123", requested);

    requested.add(Profile.ADMINISTRATEUR);

    assertThat(account.profiles()).doesNotContain(Profile.ADMINISTRATEUR);
    assertThatThrownBy(() -> account.profiles().add(Profile.ADMINISTRATEUR))
        .isInstanceOf(UnsupportedOperationException.class);
  }

  @Test
  void rejectsMissingOrInvalidMandatoryFields() {
    assertThatThrownBy(() -> UserAccount.create(null, "subject-123", Set.of()))
        .isInstanceOf(NullPointerException.class);
    assertThatThrownBy(() -> UserAccount.create(PERSON_ID, "   ", Set.of()))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> UserAccount.create(PERSON_ID, null, Set.of()))
        .isInstanceOf(NullPointerException.class);
    assertThatThrownBy(() ->
            UserAccount.create(PERSON_ID, "s".repeat(UserAccount.MAX_SUBJECT_LENGTH + 1), Set.of()))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() ->
            UserAccount.create(
                PERSON_ID, "subject-123", java.util.Arrays.asList(Profile.INTERVENANT, null)))
        .isInstanceOf(NullPointerException.class);
  }

  @Test
  void reconstitutesPersistedAccountAndEnsuresSelfServiceProfile() {
    UUID id = UUID.fromString("00000000-0000-0000-0000-000000000011");
    Instant createdAt = Instant.parse("2026-01-15T10:15:30Z");

    UserAccount account =
        UserAccount.reconstitute(
            id,
            PERSON_ID,
            "subject-123",
            AccountStatus.DISABLED,
            InvitationStatus.ACCEPTED,
            createdAt,
            Set.of(Profile.PERSONNEL_ADMINISTRATIF));

    assertThat(account.id()).isEqualTo(id);
    assertThat(account.personId()).isEqualTo(PERSON_ID);
    assertThat(account.subject()).isEqualTo("subject-123");
    assertThat(account.status()).isEqualTo(AccountStatus.DISABLED);
    assertThat(account.isActive()).isFalse();
    assertThat(account.invitationStatus()).isEqualTo(InvitationStatus.ACCEPTED);
    assertThat(account.createdAt()).isEqualTo(createdAt);
    assertThat(account.profiles())
        .containsExactly(Profile.PERSONNEL_ADMINISTRATIF, Profile.ELEVE_ADHERENT);
  }

  @Test
  void acceptsPendingInvitationWithoutChangingIdentityOrProfiles() {
    UserAccount pending = UserAccount.create(PERSON_ID, "subject-123", Set.of(Profile.INTERVENANT));

    UserAccount accepted = pending.acceptInvitation();

    assertThat(pending.invitationStatus()).isEqualTo(InvitationStatus.PENDING);
    assertThat(accepted.invitationStatus()).isEqualTo(InvitationStatus.ACCEPTED);
    assertThat(accepted.isInvitationPending()).isFalse();
    assertThat(accepted.id()).isEqualTo(pending.id());
    assertThat(accepted.personId()).isEqualTo(PERSON_ID);
    assertThat(accepted.subject()).isEqualTo("subject-123");
    assertThat(accepted.status()).isEqualTo(AccountStatus.ACTIVE);
    assertThat(accepted.createdAt()).isEqualTo(pending.createdAt());
    assertThat(accepted.profiles()).containsExactly(Profile.INTERVENANT, Profile.ELEVE_ADHERENT);
  }

  @Test
  void acceptingAnAlreadyAcceptedInvitationIsIdempotent() {
    UserAccount accepted =
        UserAccount.create(PERSON_ID, "subject-123", Set.of()).acceptInvitation();

    assertThat(accepted.acceptInvitation()).isSameAs(accepted);
    assertThat(accepted.invitationStatus()).isEqualTo(InvitationStatus.ACCEPTED);
  }

  @Test
  void assignsAdditionalProfileWithoutChangingIdentityOrStatus() {
    UserAccount account =
        UserAccount.create(PERSON_ID, "subject-123", Set.of(Profile.INTERVENANT))
            .acceptInvitation();

    UserAccount updated = account.assignProfile(Profile.PARENT_RESPONSABLE_LEGAL);

    assertThat(account.profiles()).containsExactly(Profile.INTERVENANT, Profile.ELEVE_ADHERENT);
    assertThat(updated.profiles())
        .containsExactly(
            Profile.INTERVENANT, Profile.ELEVE_ADHERENT, Profile.PARENT_RESPONSABLE_LEGAL);
    assertThat(updated.id()).isEqualTo(account.id());
    assertThat(updated.personId()).isEqualTo(PERSON_ID);
    assertThat(updated.subject()).isEqualTo("subject-123");
    assertThat(updated.status()).isEqualTo(AccountStatus.ACTIVE);
    assertThat(updated.invitationStatus()).isEqualTo(InvitationStatus.ACCEPTED);
    assertThat(updated.createdAt()).isEqualTo(account.createdAt());
  }

  @Test
  void assigningAnAlreadyHeldProfileIsIdempotent() {
    UserAccount account = UserAccount.create(PERSON_ID, "subject-123", Set.of(Profile.INTERVENANT));

    assertThat(account.assignProfile(Profile.INTERVENANT)).isSameAs(account);
    assertThat(account.assignProfile(Profile.ELEVE_ADHERENT)).isSameAs(account);
  }

  @Test
  void removesProfileButNeverTheSelfServiceProfile() {
    UserAccount account =
        UserAccount.create(
            PERSON_ID, "subject-123", Set.of(Profile.INTERVENANT, Profile.ADMINISTRATEUR));

    UserAccount updated = account.removeProfile(Profile.ADMINISTRATEUR);

    assertThat(updated.profiles()).containsExactly(Profile.INTERVENANT, Profile.ELEVE_ADHERENT);
    assertThat(updated.id()).isEqualTo(account.id());
    assertThat(updated.status()).isEqualTo(AccountStatus.ACTIVE);
    assertThatThrownBy(() -> account.removeProfile(Profile.ELEVE_ADHERENT))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("Élève / Adhérent");
  }

  @Test
  void removingAnUnheldOptionalProfileIsIdempotent() {
    UserAccount account = UserAccount.create(PERSON_ID, "subject-123", Set.of());

    assertThat(account.removeProfile(Profile.INTERVENANT)).isSameAs(account);
  }

  @Test
  void disablesAndReactivatesAccountKeepingIdentityProfilesAndInvitation() {
    UserAccount account =
        UserAccount.create(PERSON_ID, "subject-123", Set.of(Profile.INTERVENANT))
            .acceptInvitation();

    UserAccount disabled = account.disable();

    assertThat(disabled.status()).isEqualTo(AccountStatus.DISABLED);
    assertThat(disabled.isActive()).isFalse();
    assertThat(disabled.id()).isEqualTo(account.id());
    assertThat(disabled.personId()).isEqualTo(PERSON_ID);
    assertThat(disabled.subject()).isEqualTo("subject-123");
    assertThat(disabled.invitationStatus()).isEqualTo(InvitationStatus.ACCEPTED);
    assertThat(disabled.createdAt()).isEqualTo(account.createdAt());
    assertThat(disabled.profiles()).containsExactly(Profile.INTERVENANT, Profile.ELEVE_ADHERENT);
    assertThat(disabled.disable()).isSameAs(disabled);

    UserAccount reactivated = disabled.reactivate();

    assertThat(reactivated.status()).isEqualTo(AccountStatus.ACTIVE);
    assertThat(reactivated.isActive()).isTrue();
    assertThat(reactivated.id()).isEqualTo(account.id());
    assertThat(reactivated.profiles()).containsExactly(Profile.INTERVENANT, Profile.ELEVE_ADHERENT);
    assertThat(reactivated.reactivate()).isSameAs(reactivated);
  }

  @Test
  void computesEffectivePermissionsAsUnionOfProfiles() {
    UserAccount account =
        UserAccount.create(
            PERSON_ID, "subject-123", EnumSet.of(Profile.ADMINISTRATEUR, Profile.INTERVENANT));
    Map<Profile, Set<Permission>> matrix =
        Map.of(
            Profile.ADMINISTRATEUR,
            Set.of(IdentityPermissions.ACCOUNT_READ, IdentityPermissions.ACCOUNT_CREATE),
            Profile.INTERVENANT,
            Set.of(IdentityPermissions.ACCOUNT_CREATE, IdentityPermissions.ACCOUNT_UPDATE));

    assertThat(account.effectivePermissions(matrix))
        .containsExactlyInAnyOrder(
            IdentityPermissions.ACCOUNT_READ,
            IdentityPermissions.ACCOUNT_CREATE,
            IdentityPermissions.ACCOUNT_UPDATE);
  }
}
