package fr.unify.identity.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import fr.unify.identity.domain.AuditEventType;
import fr.unify.identity.domain.EmailChangeChannel;
import fr.unify.identity.domain.EmailChangeRequest;
import fr.unify.identity.domain.IdentityPermissions;
import fr.unify.identity.domain.Profile;
import fr.unify.identity.domain.UserAccount;
import fr.unify.shared.application.AccessDeniedException;
import fr.unify.shared.application.AuthorizationPort;
import fr.unify.shared.domain.Permission;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class DeleteUserAccountUseCaseTest {

  private static final UUID PERSON_ID = UUID.fromString("00000000-0000-0000-0000-000000000140");
  private static final UUID MISSING_PERSON_ID =
      UUID.fromString("00000000-0000-0000-0000-000000000141");
  private static final String ADMIN_SUBJECT = "subject-admin";
  private static final String ACCOUNT_SUBJECT = "subject-account";

  private final FakeUserAccountRepository accounts = new FakeUserAccountRepository();
  private final FakeIdentityProvider identityProvider = new FakeIdentityProvider();
  private final FakeEmailChangeRequestRepository emailChanges =
      new FakeEmailChangeRequestRepository();
  private final FakeAuditLogRecorder auditLog = new FakeAuditLogRecorder();
  private final List<Permission> requiredPermissions = new ArrayList<>();
  private final DeleteUserAccountUseCase useCase =
      new DeleteUserAccountUseCase(
          accounts,
          identityProvider,
          emailChanges,
          requiredPermissions::add,
          () -> Optional.of(ADMIN_SUBJECT),
          auditLog);

  @BeforeEach
  void setUp() {
    accounts.add(
        UserAccount.create(PERSON_ID, ACCOUNT_SUBJECT, Set.of(Profile.INTERVENANT))
            .acceptInvitation());
    emailChanges.add(
        EmailChangeRequest.create(
            PERSON_ID,
            "nouvelle@example.test",
            null,
            ACCOUNT_SUBJECT,
            EmailChangeChannel.SELF_SERVICE,
            Instant.parse("2026-12-26T10:00:00Z")));
  }

  @Test
  void deletesAccountInKeycloakAndApplicationAndAuditsIt() {
    useCase.delete(PERSON_ID);

    assertThat(requiredPermissions).containsExactly(IdentityPermissions.ACCOUNT_DELETE);
    assertThat(identityProvider.deletedSubjects()).containsExactly(ACCOUNT_SUBJECT);
    assertThat(accounts.findByPersonId(PERSON_ID)).isEmpty();
    assertThat(accounts.findBySubject(ACCOUNT_SUBJECT)).isEmpty();
    assertThat(emailChanges.findByPersonId(PERSON_ID)).isEmpty();
    assertThat(auditLog.events())
        .singleElement()
        .satisfies(event -> {
          assertThat(event.actor()).isEqualTo(ADMIN_SUBJECT);
          assertThat(event.eventType()).isEqualTo(AuditEventType.ACCOUNT_DELETED);
          assertThat(event.personId()).isEqualTo(PERSON_ID);
          assertThat(event.details()).containsEntry("profiles", "INTERVENANT,ELEVE_ADHERENT");
        });
  }

  @Test
  void refusesWhenAccountDoesNotExistWithoutCallingKeycloakOrAuditing() {
    assertThatThrownBy(() -> useCase.delete(MISSING_PERSON_ID))
        .isInstanceOf(AccountNotFoundException.class);
    assertThat(identityProvider.deletedSubjects()).isEmpty();
    assertThat(auditLog.events()).isEmpty();
  }

  @Test
  void keepsAccountWhenKeycloakIsUnavailable() {
    identityProvider.failKeycloak(true);

    assertThatThrownBy(() -> useCase.delete(PERSON_ID))
        .isInstanceOf(IdentityProviderException.class);
    assertThat(accounts.findByPersonId(PERSON_ID)).isPresent();
    assertThat(accounts.deleteCount()).isZero();
    assertThat(auditLog.events()).isEmpty();
  }

  @Test
  void refusesWhenPermissionIsDeniedWithoutCallingKeycloakOrDeleting() {
    AuthorizationPort denying =
        permission -> {
          throw new AccessDeniedException("refus");
        };
    DeleteUserAccountUseCase denied =
        new DeleteUserAccountUseCase(
            accounts,
            identityProvider,
            emailChanges,
            denying,
            () -> Optional.of(ADMIN_SUBJECT),
            auditLog);

    assertThatThrownBy(() -> denied.delete(PERSON_ID)).isInstanceOf(AccessDeniedException.class);
    assertThat(identityProvider.deletedSubjects()).isEmpty();
    assertThat(accounts.deleteCount()).isZero();
    assertThat(auditLog.events()).isEmpty();
  }

  @Test
  void refusesWhenNoActorIsAuthenticatedAfterAuthorization() {
    DeleteUserAccountUseCase anonymous =
        new DeleteUserAccountUseCase(
            accounts, identityProvider, emailChanges, permission -> {}, Optional::empty, auditLog);

    assertThatThrownBy(() -> anonymous.delete(PERSON_ID)).isInstanceOf(IllegalStateException.class);
    assertThat(identityProvider.deletedSubjects()).isEmpty();
    assertThat(accounts.deleteCount()).isZero();
    assertThat(auditLog.events()).isEmpty();
  }
}
