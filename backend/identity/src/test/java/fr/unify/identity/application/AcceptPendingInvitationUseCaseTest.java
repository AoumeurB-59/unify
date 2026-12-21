package fr.unify.identity.application;

import static org.assertj.core.api.Assertions.assertThat;

import fr.unify.identity.domain.AuditEventType;
import fr.unify.identity.domain.InvitationStatus;
import fr.unify.identity.domain.Profile;
import fr.unify.identity.domain.UserAccount;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class AcceptPendingInvitationUseCaseTest {

  private static final UUID PERSON_ID = UUID.fromString("00000000-0000-0000-0000-000000000099");
  private static final String SUBJECT = "subject-invite";

  private final FakeUserAccountRepository accounts = new FakeUserAccountRepository();
  private final FakeAuditLogRecorder auditLog = new FakeAuditLogRecorder();
  private final AcceptPendingInvitationUseCase useCase =
      new AcceptPendingInvitationUseCase(accounts, auditLog);

  @Test
  void acceptsPendingInvitationAndAuditsTransitionOnce() {
    UserAccount pending = UserAccount.create(PERSON_ID, SUBJECT, Set.of(Profile.INTERVENANT));
    accounts.add(pending);

    UserAccount accepted = useCase.acceptIfPending(SUBJECT, pending);

    assertThat(accepted.invitationStatus()).isEqualTo(InvitationStatus.ACCEPTED);
    assertThat(accounts.findBySubject(SUBJECT))
        .get()
        .extracting(UserAccount::invitationStatus)
        .isEqualTo(InvitationStatus.ACCEPTED);
    assertThat(auditLog.events())
        .singleElement()
        .satisfies(event -> {
          assertThat(event.actor()).isEqualTo(SUBJECT);
          assertThat(event.eventType()).isEqualTo(AuditEventType.INVITATION_ACCEPTED);
          assertThat(event.personId()).isEqualTo(PERSON_ID);
          assertThat(event.details()).containsEntry("profiles", "INTERVENANT,ELEVE_ADHERENT");
        });
  }

  @Test
  void doesNothingWhenInvitationIsAlreadyAccepted() {
    UserAccount accepted = UserAccount.create(PERSON_ID, SUBJECT, Set.of()).acceptInvitation();
    accounts.add(accepted);

    assertThat(useCase.acceptIfPending(SUBJECT, accepted)).isSameAs(accepted);
    assertThat(auditLog.events()).isEmpty();
    assertThat(accounts.saveCount()).isZero();
  }

  @Test
  void doesNotDuplicateAuditWhenConcurrentRequestAlreadyAcceptedInvitation() {
    UserAccount pending = UserAccount.create(PERSON_ID, SUBJECT, Set.of());
    accounts.add(pending);
    accounts.rejectInvitationTransition();

    UserAccount resolved = useCase.acceptIfPending(SUBJECT, pending);

    assertThat(resolved).isSameAs(pending);
    assertThat(auditLog.events()).isEmpty();
    assertThat(accounts.saveCount()).isZero();
  }

  @Test
  void leavesAccountUntouchedWhenRepositoryHasNoPendingTransition() {
    UserAccount pending = UserAccount.create(PERSON_ID, SUBJECT, Set.of());

    assertThat(useCase.acceptIfPending(SUBJECT, pending)).isSameAs(pending);
    assertThat(auditLog.events()).isEmpty();
  }
}
