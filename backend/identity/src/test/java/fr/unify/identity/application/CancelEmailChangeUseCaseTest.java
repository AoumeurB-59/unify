package fr.unify.identity.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import fr.unify.identity.domain.AccountStatus;
import fr.unify.identity.domain.AuditEventType;
import fr.unify.identity.domain.EmailChangeChannel;
import fr.unify.identity.domain.EmailChangeRequest;
import fr.unify.identity.domain.InvitationStatus;
import fr.unify.identity.domain.Profile;
import fr.unify.identity.domain.UserAccount;
import fr.unify.shared.application.AccessDeniedException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class CancelEmailChangeUseCaseTest {

  private static final UUID PERSON_ID = UUID.fromString("00000000-0000-0000-0000-000000000801");
  private static final UUID OTHER_PERSON_ID =
      UUID.fromString("00000000-0000-0000-0000-000000000802");
  private static final String SUBJECT = "subject-marie";
  private static final Instant NOW = Instant.parse("2026-12-26T10:00:00Z");

  private final FakeUserAccountRepository accounts = new FakeUserAccountRepository();
  private final FakeEmailChangeRequestRepository requests = new FakeEmailChangeRequestRepository();
  private final FakeAuditLogRecorder auditLog = new FakeAuditLogRecorder();
  private Optional<String> subject = Optional.of(SUBJECT);
  private final CancelEmailChangeUseCase useCase =
      new CancelEmailChangeUseCase(
          () -> subject, accounts, requests, auditLog, Clock.fixed(NOW, ZoneOffset.UTC));

  @BeforeEach
  void setUp() {
    accounts.add(
        UserAccount.create(PERSON_ID, SUBJECT, Set.of(Profile.INTERVENANT)).acceptInvitation());
  }

  @Test
  void cancelsPendingRequestAndAuditsCancelledWithRequesterActor() {
    requests.add(
        EmailChangeRequest.create(
            PERSON_ID,
            "nouvelle@example.test",
            "ar",
            SUBJECT,
            EmailChangeChannel.SELF_SERVICE,
            NOW.minus(Duration.ofMinutes(5))));

    useCase.cancel();

    assertThat(requests.findByPersonId(PERSON_ID)).isEmpty();
    assertThat(requests.deleteExpiredCalls()).isEqualTo(1);
    assertThat(auditLog.events())
        .singleElement()
        .satisfies(event -> {
          assertThat(event.actor()).isEqualTo(SUBJECT);
          assertThat(event.eventType()).isEqualTo(AuditEventType.PERSON_EMAIL_CHANGE_CANCELLED);
          assertThat(event.personId()).isEqualTo(PERSON_ID);
          assertThat(event.details())
              .containsExactlyEntriesOf(java.util.Map.of("channel", "SELF_SERVICE"));
        });
  }

  @Test
  void isIdempotentWithoutAuditWhenNoPendingRequest() {
    useCase.cancel();

    assertThat(requests.size()).isZero();
    assertThat(auditLog.events()).isEmpty();
  }

  @Test
  void removesExpiredRequestWithoutAuditingCancellation() {
    requests.add(
        EmailChangeRequest.create(
            PERSON_ID,
            "nouvelle@example.test",
            null,
            SUBJECT,
            EmailChangeChannel.SELF_SERVICE,
            NOW.minus(Duration.ofHours(24))));

    useCase.cancel();

    assertThat(requests.size()).isZero();
    assertThat(auditLog.events()).isEmpty();
  }

  @Test
  void refusesDisabledAccountMissingAccountAndUnauthenticatedSubject() {
    subject = Optional.of("subject-sans-compte");
    assertThatThrownBy(useCase::cancel).isInstanceOf(AccountNotFoundException.class);

    subject = Optional.of("subject-desactive");
    accounts.add(
        UserAccount.reconstitute(
            UUID.randomUUID(),
            PERSON_ID,
            "subject-desactive",
            AccountStatus.DISABLED,
            InvitationStatus.ACCEPTED,
            NOW,
            Set.of(Profile.ELEVE_ADHERENT)));
    assertThatThrownBy(useCase::cancel).isInstanceOf(AccessDeniedException.class);

    subject = Optional.empty();
    assertThatThrownBy(useCase::cancel).isInstanceOf(AccessDeniedException.class);
    assertThat(requests.size()).isZero();
  }

  @Test
  void doesNotTouchAnotherPersonsPendingRequest() {
    requests.add(
        EmailChangeRequest.create(
            OTHER_PERSON_ID,
            "autre@example.test",
            null,
            "subject-autre",
            EmailChangeChannel.SELF_SERVICE,
            NOW));

    useCase.cancel();

    assertThat(requests.findByPersonId(OTHER_PERSON_ID)).isPresent();
    assertThat(auditLog.events()).isEmpty();
  }
}
