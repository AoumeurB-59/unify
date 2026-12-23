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

class RevokeAccountSessionsUseCaseTest {

  private static final UUID PERSON_ID = UUID.fromString("00000000-0000-0000-0000-000000000150");
  private static final UUID MISSING_PERSON_ID =
      UUID.fromString("00000000-0000-0000-0000-000000000151");
  private static final String ADMIN_SUBJECT = "subject-admin";
  private static final String ACCOUNT_SUBJECT = "subject-account";

  private final FakeUserAccountRepository accounts = new FakeUserAccountRepository();
  private final FakeIdentityProvider identityProvider = new FakeIdentityProvider();
  private final FakeAuditLogRecorder auditLog = new FakeAuditLogRecorder();
  private final List<String> revokedSessionSubjects = new ArrayList<>();
  private final List<Permission> requiredPermissions = new ArrayList<>();
  private final RevokeAccountSessionsUseCase useCase =
      new RevokeAccountSessionsUseCase(
          accounts,
          identityProvider,
          requiredPermissions::add,
          () -> Optional.of(ADMIN_SUBJECT),
          auditLog,
          revokedSessionSubjects::add);

  @BeforeEach
  void setUp() {
    accounts.add(
        UserAccount.create(PERSON_ID, ACCOUNT_SUBJECT, Set.of(Profile.INTERVENANT))
            .acceptInvitation());
  }

  @Test
  void revokesAllActiveSessionsAndAuditsIt() {
    useCase.revokeSessions(PERSON_ID);

    assertThat(requiredPermissions).containsExactly(IdentityPermissions.ACCOUNT_UPDATE);
    assertThat(identityProvider.revokedSubjects()).containsExactly(ACCOUNT_SUBJECT);
    assertThat(revokedSessionSubjects).containsExactly(ACCOUNT_SUBJECT);
    assertThat(accounts.saveCount()).isZero();
    assertThat(auditLog.events())
        .singleElement()
        .satisfies(event -> {
          assertThat(event.actor()).isEqualTo(ADMIN_SUBJECT);
          assertThat(event.eventType()).isEqualTo(AuditEventType.ACCOUNT_SESSIONS_REVOKED);
          assertThat(event.personId()).isEqualTo(PERSON_ID);
        });
  }

  @Test
  void alsoRevokesSessionsOfDisabledAccount() {
    accounts.add(
        UserAccount.create(PERSON_ID, ACCOUNT_SUBJECT, Set.of(Profile.INTERVENANT)).disable());

    useCase.revokeSessions(PERSON_ID);

    assertThat(identityProvider.revokedSubjects()).containsExactly(ACCOUNT_SUBJECT);
    assertThat(auditLog.events()).hasSize(1);
  }

  @Test
  void recordsNoAuditWhenKeycloakIsUnavailable() {
    identityProvider.failKeycloak(true);

    assertThatThrownBy(() -> useCase.revokeSessions(PERSON_ID))
        .isInstanceOf(IdentityProviderException.class);
    assertThat(identityProvider.revokedSubjects()).isEmpty();
    assertThat(revokedSessionSubjects).isEmpty();
    assertThat(auditLog.events()).isEmpty();
  }

  @Test
  void refusesWhenAccountDoesNotExist() {
    assertThatThrownBy(() -> useCase.revokeSessions(MISSING_PERSON_ID))
        .isInstanceOf(AccountNotFoundException.class);
    assertThat(identityProvider.revokedSubjects()).isEmpty();
  }

  @Test
  void refusesWhenPermissionIsDeniedWithoutCallingKeycloak() {
    AuthorizationPort denying =
        permission -> {
          throw new AccessDeniedException("refus");
        };
    RevokeAccountSessionsUseCase denied =
        new RevokeAccountSessionsUseCase(
            accounts,
            identityProvider,
            denying,
            () -> Optional.of(ADMIN_SUBJECT),
            auditLog,
            revokedSessionSubjects::add);

    assertThatThrownBy(() -> denied.revokeSessions(PERSON_ID))
        .isInstanceOf(AccessDeniedException.class);
    assertThat(identityProvider.revokedSubjects()).isEmpty();
    assertThat(auditLog.events()).isEmpty();
  }

  @Test
  void refusesWhenNoActorIsAuthenticatedAfterAuthorization() {
    RevokeAccountSessionsUseCase anonymous =
        new RevokeAccountSessionsUseCase(
            accounts,
            identityProvider,
            permission -> {},
            Optional::empty,
            auditLog,
            revokedSessionSubjects::add);

    assertThatThrownBy(() -> anonymous.revokeSessions(PERSON_ID))
        .isInstanceOf(IllegalStateException.class);
    assertThat(identityProvider.revokedSubjects()).isEmpty();
  }
}
