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
import org.junit.jupiter.api.Test;

class CreateUserAccountUseCaseTest {

  private static final UUID PERSON_ID = UUID.fromString("00000000-0000-0000-0000-000000000040");
  private static final String ADMIN_SUBJECT = "subject-admin";

  private final FakeUserAccountRepository accounts = new FakeUserAccountRepository();
  private final FakeAuditLogRecorder auditLog = new FakeAuditLogRecorder();
  private final List<Permission> requiredPermissions = new ArrayList<>();
  private final AuthorizationPort authorization = requiredPermissions::add;
  private final CreateUserAccountUseCase useCase =
      new CreateUserAccountUseCase(
          accounts, authorization, () -> Optional.of(ADMIN_SUBJECT), auditLog);

  @Test
  void requiresAccountCreatePermissionBeforeSaving() {
    useCase.create(PERSON_ID, "  subject-new  ", Set.of(Profile.ADMINISTRATEUR));

    assertThat(requiredPermissions).containsExactly(IdentityPermissions.ACCOUNT_CREATE);
  }

  @Test
  void refusesCreationWhenPermissionIsDenied() {
    AuthorizationPort denying =
        permission -> {
          throw new AccessDeniedException("refus");
        };
    CreateUserAccountUseCase denied =
        new CreateUserAccountUseCase(accounts, denying, () -> Optional.of(ADMIN_SUBJECT), auditLog);

    assertThatThrownBy(
            () -> denied.create(PERSON_ID, "subject-refused", Set.of(Profile.ADMINISTRATEUR)))
        .isInstanceOf(AccessDeniedException.class);
    assertThat(accounts.saveCount()).isZero();
    assertThat(accounts.findBySubject("subject-refused")).isEmpty();
    assertThat(auditLog.events()).isEmpty();
  }

  @Test
  void createsAccountWithSelfServiceProfileSavesAndAuditsIt() {
    UserAccount account =
        useCase.create(PERSON_ID, "  subject-new  ", Set.of(Profile.ADMINISTRATEUR));

    assertThat(account.personId()).isEqualTo(PERSON_ID);
    assertThat(account.subject()).isEqualTo("subject-new");
    assertThat(account.profiles()).containsExactly(Profile.ADMINISTRATEUR, Profile.ELEVE_ADHERENT);
    assertThat(accounts.findBySubject("subject-new")).isPresent();
    assertThat(accounts.saveCount()).isEqualTo(1);
    assertThat(auditLog.events())
        .singleElement()
        .satisfies(event -> {
          assertThat(event.actor()).isEqualTo(ADMIN_SUBJECT);
          assertThat(event.eventType()).isEqualTo(AuditEventType.ACCOUNT_CREATED);
          assertThat(event.personId()).isEqualTo(PERSON_ID);
          assertThat(event.details()).containsEntry("profiles", "ADMINISTRATEUR,ELEVE_ADHERENT");
        });
  }

  @Test
  void rejectsSecondAccountForSamePersonWithoutAudit() {
    accounts.add(UserAccount.create(PERSON_ID, "subject-existing", Set.of()));

    assertThatThrownBy(
            () -> useCase.create(PERSON_ID, "subject-other", Set.of(Profile.INTERVENANT)))
        .isInstanceOf(UserAccountAlreadyExistsForPersonException.class);
    assertThat(accounts.saveCount()).isZero();
    assertThat(accounts.findBySubject("subject-other")).isEqualTo(Optional.empty());
    assertThat(auditLog.events()).isEmpty();
  }
}
