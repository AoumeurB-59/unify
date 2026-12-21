package fr.unify.identity.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import fr.unify.identity.domain.AccountStatus;
import fr.unify.identity.domain.AuditEventType;
import fr.unify.identity.domain.IdentityPermissions;
import fr.unify.identity.domain.InvitationStatus;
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
import org.junit.jupiter.api.Test;

class ResendInvitationUseCaseTest {

  private static final UUID PERSON_ID = UUID.fromString("00000000-0000-0000-0000-000000000095");
  private static final String ADMIN_SUBJECT = "subject-admin";

  private final FakeUserAccountRepository accounts = new FakeUserAccountRepository();
  private final FakeIdentityProvider identityProvider = new FakeIdentityProvider();
  private final FakeAuditLogRecorder auditLog = new FakeAuditLogRecorder();
  private final List<Permission> requiredPermissions = new ArrayList<>();
  private final ResendInvitationUseCase useCase =
      new ResendInvitationUseCase(
          accounts,
          identityProvider,
          requiredPermissions::add,
          () -> Optional.of(ADMIN_SUBJECT),
          auditLog);

  @Test
  void resendsActivationEmailForPendingInvitationAndAuditsIt() {
    UserAccount pending =
        UserAccount.create(PERSON_ID, "subject-invite", Set.of(Profile.INTERVENANT));
    accounts.add(pending);

    UserAccount account = useCase.resend(PERSON_ID);

    assertThat(account.id()).isEqualTo(pending.id());
    assertThat(requiredPermissions).containsExactly(IdentityPermissions.ACCOUNT_UPDATE);
    assertThat(identityProvider.activationSubjects()).containsExactly("subject-invite");
    assertThat(auditLog.events())
        .singleElement()
        .satisfies(event -> {
          assertThat(event.actor()).isEqualTo(ADMIN_SUBJECT);
          assertThat(event.eventType()).isEqualTo(AuditEventType.INVITATION_RESENT);
          assertThat(event.personId()).isEqualTo(PERSON_ID);
          assertThat(event.details()).containsEntry("profiles", "INTERVENANT,ELEVE_ADHERENT");
        });
  }

  @Test
  void refusesWhenPermissionIsDenied() {
    accounts.add(UserAccount.create(PERSON_ID, "subject-invite", Set.of()));
    AuthorizationPort denying =
        permission -> {
          throw new AccessDeniedException("refus");
        };
    ResendInvitationUseCase denied =
        new ResendInvitationUseCase(
            accounts, identityProvider, denying, () -> Optional.of(ADMIN_SUBJECT), auditLog);

    assertThatThrownBy(() -> denied.resend(PERSON_ID)).isInstanceOf(AccessDeniedException.class);
    assertThat(identityProvider.activationSubjects()).isEmpty();
    assertThat(auditLog.events()).isEmpty();
  }

  @Test
  void refusesWhenPersonHasNoAccount() {
    assertThatThrownBy(() -> useCase.resend(PERSON_ID))
        .isInstanceOf(AccountNotFoundException.class);
    assertThat(identityProvider.activationSubjects()).isEmpty();
    assertThat(auditLog.events()).isEmpty();
  }

  @Test
  void failsWhenNoSubjectIsAuthenticatedAfterAuthorization() {
    accounts.add(UserAccount.create(PERSON_ID, "subject-invite", Set.of()));
    ResendInvitationUseCase anonymous =
        new ResendInvitationUseCase(
            accounts, identityProvider, permission -> {}, Optional::empty, auditLog);

    assertThatThrownBy(() -> anonymous.resend(PERSON_ID)).isInstanceOf(IllegalStateException.class);
    assertThat(auditLog.events()).isEmpty();
  }

  @Test
  void refusesToResendAlreadyAcceptedInvitation() {
    accounts.add(
        UserAccount.reconstitute(
            UUID.randomUUID(),
            PERSON_ID,
            "subject-accepted",
            AccountStatus.ACTIVE,
            InvitationStatus.ACCEPTED,
            Instant.parse("2026-01-15T10:15:30Z"),
            Set.of(Profile.INTERVENANT)));

    assertThatThrownBy(() -> useCase.resend(PERSON_ID))
        .isInstanceOf(InvitationAlreadyAcceptedException.class);
    assertThat(identityProvider.activationSubjects()).isEmpty();
    assertThat(auditLog.events()).isEmpty();
  }

  @Test
  void leavesInvitationUnchangedWhenKeycloakFails() {
    accounts.add(UserAccount.create(PERSON_ID, "subject-invite", Set.of()));
    identityProvider.failActivation(true);

    assertThatThrownBy(() -> useCase.resend(PERSON_ID))
        .isInstanceOf(IdentityProviderException.class);
    assertThat(auditLog.events()).isEmpty();
    assertThat(accounts.findByPersonId(PERSON_ID))
        .get()
        .extracting(UserAccount::invitationStatus)
        .isEqualTo(InvitationStatus.PENDING);
  }
}
