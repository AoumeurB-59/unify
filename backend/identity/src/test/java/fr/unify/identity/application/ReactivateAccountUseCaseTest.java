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

class ReactivateAccountUseCaseTest {

  private static final UUID PERSON_ID = UUID.fromString("00000000-0000-0000-0000-000000000140");
  private static final UUID MISSING_PERSON_ID =
      UUID.fromString("00000000-0000-0000-0000-000000000141");
  private static final String ADMIN_SUBJECT = "subject-admin";
  private static final String ACCOUNT_SUBJECT = "subject-account";

  private final FakeUserAccountRepository accounts = new FakeUserAccountRepository();
  private final FakeIdentityProvider identityProvider = new FakeIdentityProvider();
  private final FakeAuditLogRecorder auditLog = new FakeAuditLogRecorder();
  private final List<Permission> requiredPermissions = new ArrayList<>();
  private final ReactivateAccountUseCase useCase =
      new ReactivateAccountUseCase(
          accounts,
          identityProvider,
          requiredPermissions::add,
          () -> Optional.of(ADMIN_SUBJECT),
          auditLog);

  @BeforeEach
  void setUp() {
    accounts.add(
        UserAccount.create(PERSON_ID, ACCOUNT_SUBJECT, Set.of(Profile.INTERVENANT))
            .acceptInvitation()
            .disable());
  }

  @Test
  void reactivatesAccountInKeycloakAndApplicationAndAuditsIt() {
    UserAccount reactivated = useCase.reactivate(PERSON_ID);

    assertThat(requiredPermissions).containsExactly(IdentityPermissions.ACCOUNT_UPDATE);
    assertThat(reactivated.status()).isEqualTo(AccountStatus.ACTIVE);
    assertThat(identityProvider.enabledSubjects()).containsExactly(ACCOUNT_SUBJECT);
    assertThat(accounts.findByPersonId(PERSON_ID))
        .get()
        .extracting(UserAccount::status)
        .isEqualTo(AccountStatus.ACTIVE);
    assertThat(accounts.saveCount()).isEqualTo(1);
    assertThat(auditLog.events())
        .singleElement()
        .satisfies(event -> {
          assertThat(event.actor()).isEqualTo(ADMIN_SUBJECT);
          assertThat(event.eventType()).isEqualTo(AuditEventType.ACCOUNT_REACTIVATED);
          assertThat(event.personId()).isEqualTo(PERSON_ID);
          assertThat(event.details()).containsEntry("profiles", "INTERVENANT,ELEVE_ADHERENT");
        });
  }

  @Test
  void refusesToReactivateAnAlreadyActiveAccount() {
    accounts.add(
        UserAccount.create(PERSON_ID, ACCOUNT_SUBJECT, Set.of(Profile.INTERVENANT))
            .acceptInvitation());

    assertThatThrownBy(() -> useCase.reactivate(PERSON_ID))
        .isInstanceOf(AccountAlreadyActiveException.class);
    assertThat(identityProvider.enabledSubjects()).isEmpty();
    assertThat(accounts.saveCount()).isZero();
    assertThat(auditLog.events()).isEmpty();
  }

  @Test
  void leavesAccountDisabledWhenKeycloakIsUnavailable() {
    identityProvider.failLifecycle(true);

    assertThatThrownBy(() -> useCase.reactivate(PERSON_ID))
        .isInstanceOf(IdentityProviderException.class);
    assertThat(accounts.findByPersonId(PERSON_ID))
        .get()
        .extracting(UserAccount::status)
        .isEqualTo(AccountStatus.DISABLED);
    assertThat(accounts.saveCount()).isZero();
    assertThat(auditLog.events()).isEmpty();
  }

  @Test
  void refusesWhenAccountDoesNotExist() {
    assertThatThrownBy(() -> useCase.reactivate(MISSING_PERSON_ID))
        .isInstanceOf(AccountNotFoundException.class);
    assertThat(identityProvider.enabledSubjects()).isEmpty();
    assertThat(accounts.saveCount()).isZero();
  }

  @Test
  void refusesWhenPermissionIsDeniedWithoutCallingKeycloakOrSaving() {
    AuthorizationPort denying =
        permission -> {
          throw new AccessDeniedException("refus");
        };
    ReactivateAccountUseCase denied =
        new ReactivateAccountUseCase(
            accounts, identityProvider, denying, () -> Optional.of(ADMIN_SUBJECT), auditLog);

    assertThatThrownBy(() -> denied.reactivate(PERSON_ID))
        .isInstanceOf(AccessDeniedException.class);
    assertThat(identityProvider.enabledSubjects()).isEmpty();
    assertThat(accounts.saveCount()).isZero();
    assertThat(auditLog.events()).isEmpty();
  }
}
