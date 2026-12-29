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

class RemoveProfileUseCaseTest {

  private static final UUID PERSON_ID = UUID.fromString("00000000-0000-0000-0000-000000000120");
  private static final UUID MISSING_PERSON_ID =
      UUID.fromString("00000000-0000-0000-0000-000000000121");
  private static final String ADMIN_SUBJECT = "subject-admin";

  private final FakeUserAccountRepository accounts = new FakeUserAccountRepository();
  private final FakeProfileRepository profiles = FakeProfileRepository.withBuiltIns();
  private final FakeAuditLogRecorder auditLog = new FakeAuditLogRecorder();
  private final List<Permission> requiredPermissions = new ArrayList<>();
  private final RemoveProfileUseCase useCase =
      new RemoveProfileUseCase(
          accounts, profiles, requiredPermissions::add, () -> Optional.of(ADMIN_SUBJECT), auditLog);

  @BeforeEach
  void setUp() {
    accounts.add(
        UserAccount.create(
                PERSON_ID, "subject-account", Set.of(Profile.INTERVENANT, Profile.ADMINISTRATEUR))
            .acceptInvitation());
  }

  @Test
  void removesProfileAndAuditsTheChange() {
    UserAccount updated = useCase.remove(PERSON_ID, Profile.ADMINISTRATEUR);

    assertThat(requiredPermissions).containsExactly(IdentityPermissions.ACCOUNT_UPDATE);
    assertThat(updated.profiles()).containsExactly(Profile.INTERVENANT, Profile.ELEVE_ADHERENT);
    assertThat(accounts.findByPersonId(PERSON_ID))
        .get()
        .extracting(UserAccount::profiles)
        .isEqualTo(Set.of(Profile.INTERVENANT, Profile.ELEVE_ADHERENT));
    assertThat(accounts.saveCount()).isEqualTo(1);
    assertThat(auditLog.events())
        .singleElement()
        .satisfies(event -> {
          assertThat(event.actor()).isEqualTo(ADMIN_SUBJECT);
          assertThat(event.eventType()).isEqualTo(AuditEventType.ACCOUNT_PROFILES_CHANGED);
          assertThat(event.personId()).isEqualTo(PERSON_ID);
          assertThat(event.details())
              .containsEntry("profile", "ADMINISTRATEUR")
              .containsEntry("change", "REMOVED")
              .containsEntry("before", "ADMINISTRATEUR,INTERVENANT,ELEVE_ADHERENT")
              .containsEntry("after", "INTERVENANT,ELEVE_ADHERENT");
        });
  }

  @Test
  void neverRemovesTheSelfServiceProfile() {
    assertThatThrownBy(() -> useCase.remove(PERSON_ID, Profile.ELEVE_ADHERENT))
        .isInstanceOf(SelfServiceProfileRequiredException.class)
        .hasMessageContaining("Élève / Adhérent");
    assertThat(accounts.saveCount()).isZero();
    assertThat(auditLog.events()).isEmpty();
  }

  @Test
  void refusesProfileNotAssignedToAccount() {
    assertThatThrownBy(() -> useCase.remove(PERSON_ID, Profile.PARENT_RESPONSABLE_LEGAL))
        .isInstanceOf(ProfileNotAssignedException.class)
        .hasMessageContaining("PARENT_RESPONSABLE_LEGAL");
    assertThat(accounts.saveCount()).isZero();
    assertThat(auditLog.events()).isEmpty();
  }

  @Test
  void rejectsMissingProfile() {
    assertThatThrownBy(() -> useCase.remove(PERSON_ID, null))
        .isInstanceOf(AccountValidationException.class)
        .satisfies(exception -> {
          AccountValidationException validation = (AccountValidationException) exception;
          assertThat(validation.errors())
              .containsExactly(new AccountFieldError("profile", "REQUIRED"));
        });
    assertThat(accounts.saveCount()).isZero();
  }

  @Test
  void refusesWhenAccountDoesNotExist() {
    assertThatThrownBy(() -> useCase.remove(MISSING_PERSON_ID, Profile.INTERVENANT))
        .isInstanceOf(AccountNotFoundException.class);
    assertThat(accounts.saveCount()).isZero();
    assertThat(auditLog.events()).isEmpty();
  }

  @Test
  void refusesWhenPermissionIsDeniedWithoutSaving() {
    AuthorizationPort denying =
        permission -> {
          throw new AccessDeniedException("refus");
        };
    RemoveProfileUseCase denied =
        new RemoveProfileUseCase(
            accounts, profiles, denying, () -> Optional.of(ADMIN_SUBJECT), auditLog);

    assertThatThrownBy(() -> denied.remove(PERSON_ID, Profile.ADMINISTRATEUR))
        .isInstanceOf(AccessDeniedException.class);
    assertThat(accounts.saveCount()).isZero();
    assertThat(auditLog.events()).isEmpty();
  }

  @Test
  void refusesWhenNoActorIsAuthenticatedAfterAuthorization() {
    RemoveProfileUseCase anonymous =
        new RemoveProfileUseCase(accounts, profiles, permission -> {}, Optional::empty, auditLog);

    assertThatThrownBy(() -> anonymous.remove(PERSON_ID, Profile.ADMINISTRATEUR))
        .isInstanceOf(IllegalStateException.class);
    assertThat(accounts.saveCount()).isZero();
  }
}
