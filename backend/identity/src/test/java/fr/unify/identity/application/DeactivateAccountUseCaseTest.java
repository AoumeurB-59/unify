package fr.unify.identity.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import fr.unify.identity.domain.AccountStatus;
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

class DeactivateAccountUseCaseTest {

  private static final UUID PERSON_ID = UUID.fromString("00000000-0000-0000-0000-000000000130");
  private static final UUID MISSING_PERSON_ID =
      UUID.fromString("00000000-0000-0000-0000-000000000131");
  private static final String ADMIN_SUBJECT = "subject-admin";
  private static final String ACCOUNT_SUBJECT = "subject-account";

  private final FakeUserAccountRepository accounts = new FakeUserAccountRepository();
  private final FakeIdentityProvider identityProvider = new FakeIdentityProvider();
  private final FakeAuditLogRecorder auditLog = new FakeAuditLogRecorder();
  private final List<Permission> requiredPermissions = new ArrayList<>();
  private final DeactivateAccountUseCase useCase =
      new DeactivateAccountUseCase(
          accounts,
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
  void disablesAccountInKeycloakAndApplicationAndAuditsIt() {
    UserAccount disabled = useCase.deactivate(PERSON_ID);

    assertThat(requiredPermissions).containsExactly(IdentityPermissions.ACCOUNT_UPDATE);
    assertThat(disabled.status()).isEqualTo(AccountStatus.DISABLED);
    assertThat(identityProvider.disabledSubjects()).containsExactly(ACCOUNT_SUBJECT);
    assertThat(identityProvider.revokedSubjects()).isEmpty();
    assertThat(accounts.findByPersonId(PERSON_ID))
        .get()
        .extracting(UserAccount::status)
        .isEqualTo(AccountStatus.DISABLED);
    assertThat(accounts.saveCount()).isEqualTo(1);
    assertThat(auditLog.events())
        .singleElement()
        .satisfies(event -> {
          assertThat(event.actor()).isEqualTo(ADMIN_SUBJECT);
          assertThat(event.eventType()).isEqualTo(AuditEventType.ACCOUNT_DISABLED);
          assertThat(event.personId()).isEqualTo(PERSON_ID);
          assertThat(event.details()).containsEntry("profiles", "INTERVENANT,ELEVE_ADHERENT");
        });
  }

  @Test
  void refusesToDeactivateAnAlreadyDisabledAccount() {
    accounts.add(
        UserAccount.create(PERSON_ID, ACCOUNT_SUBJECT, Set.of(Profile.INTERVENANT))
            .acceptInvitation()
            .disable());

    assertThatThrownBy(() -> useCase.deactivate(PERSON_ID))
        .isInstanceOf(AccountAlreadyDisabledException.class);
    assertThat(identityProvider.disabledSubjects()).isEmpty();
    assertThat(accounts.saveCount()).isZero();
    assertThat(auditLog.events()).isEmpty();
  }

  @Test
  void leavesAccountActiveWhenKeycloakIsUnavailable() {
    identityProvider.failLifecycle(true);

    assertThatThrownBy(() -> useCase.deactivate(PERSON_ID))
        .isInstanceOf(IdentityProviderException.class);
    assertThat(accounts.findByPersonId(PERSON_ID))
        .get()
        .extracting(UserAccount::isActive)
        .isEqualTo(true);
    assertThat(accounts.saveCount()).isZero();
    assertThat(auditLog.events()).isEmpty();
  }

  @Test
  void refusesWhenAccountDoesNotExist() {
    assertThatThrownBy(() -> useCase.deactivate(MISSING_PERSON_ID))
        .isInstanceOf(AccountNotFoundException.class);
    assertThat(identityProvider.disabledSubjects()).isEmpty();
    assertThat(accounts.saveCount()).isZero();
  }

  @Test
  void refusesWhenPermissionIsDeniedWithoutCallingKeycloakOrSaving() {
    AuthorizationPort denying =
        permission -> {
          throw new AccessDeniedException("refus");
        };
    DeactivateAccountUseCase denied =
        new DeactivateAccountUseCase(
            accounts, identityProvider, denying, () -> Optional.of(ADMIN_SUBJECT), auditLog);

    assertThatThrownBy(() -> denied.deactivate(PERSON_ID))
        .isInstanceOf(AccessDeniedException.class);
    assertThat(identityProvider.disabledSubjects()).isEmpty();
    assertThat(accounts.saveCount()).isZero();
    assertThat(auditLog.events()).isEmpty();
  }

  @Test
  void refusesWhenNoActorIsAuthenticatedAfterAuthorization() {
    DeactivateAccountUseCase anonymous =
        new DeactivateAccountUseCase(
            accounts, identityProvider, permission -> {}, Optional::empty, auditLog);

    assertThatThrownBy(() -> anonymous.deactivate(PERSON_ID))
        .isInstanceOf(IllegalStateException.class);
    assertThat(identityProvider.disabledSubjects()).isEmpty();
    assertThat(accounts.saveCount()).isZero();
  }
}
