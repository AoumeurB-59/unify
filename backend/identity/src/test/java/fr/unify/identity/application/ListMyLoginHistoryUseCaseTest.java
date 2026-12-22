package fr.unify.identity.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import fr.unify.identity.domain.AuditEntry;
import fr.unify.identity.domain.AuditEventType;
import fr.unify.identity.domain.Profile;
import fr.unify.identity.domain.UserAccount;
import fr.unify.shared.application.AccessDeniedException;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ListMyLoginHistoryUseCaseTest {

  private static final UUID ALICE_PERSON_ID =
      UUID.fromString("00000000-0000-0000-0000-000000000121");
  private static final UUID BOB_PERSON_ID = UUID.fromString("00000000-0000-0000-0000-000000000122");

  private final FakeUserAccountRepository accounts = new FakeUserAccountRepository();
  private final FakeAuditLogRepository repository = new FakeAuditLogRepository();
  private final FakeAuditLogRecorder auditLog = new FakeAuditLogRecorder();
  private final PersonPseudonymizer pseudonymizer = personId -> "psn-" + personId;
  private Optional<String> subject = Optional.of("subject-alice");
  private final ListMyLoginHistoryUseCase useCase =
      new ListMyLoginHistoryUseCase(
          () -> subject,
          accounts,
          pseudonymizer,
          repository,
          auditLog,
          new AcceptPendingInvitationUseCase(accounts, auditLog));

  private void addAliceAndBobAccounts() {
    accounts.add(UserAccount.create(ALICE_PERSON_ID, "subject-alice", Set.of(Profile.INTERVENANT)));
    accounts.add(UserAccount.create(BOB_PERSON_ID, "subject-bob", Set.of()));
  }

  private AuditEntry entry(long sequence, AuditEventType type, String pseudonym) {
    return AuditEntry.reconstitute(
        UUID.randomUUID(),
        sequence,
        Instant.parse("2026-12-22T10:00:00Z").plusSeconds(sequence),
        "keycloak",
        type,
        pseudonym,
        "corr-" + sequence,
        Map.of("eventId", "evt-" + sequence),
        null,
        "a".repeat(64));
  }

  @Test
  void returnsOnlyOwnAuthenticationEventsNewestFirstWithPagination() {
    addAliceAndBobAccounts();
    repository.add(entry(1, AuditEventType.LOGIN_SUCCEEDED, "psn-" + ALICE_PERSON_ID));
    repository.add(entry(2, AuditEventType.ACCESS_DENIED, "psn-" + ALICE_PERSON_ID));
    repository.add(entry(3, AuditEventType.LOGIN_FAILED, "psn-" + ALICE_PERSON_ID));
    repository.add(entry(4, AuditEventType.LOGIN_SUCCEEDED, "psn-" + BOB_PERSON_ID));
    repository.add(entry(5, AuditEventType.RECOVERY_CODE_USED, "psn-" + ALICE_PERSON_ID));

    AuditPageResult page = useCase.list(0, 2);

    assertThat(repository.lastAuthenticationPseudonym()).isEqualTo("psn-" + ALICE_PERSON_ID);
    assertThat(repository.lastAuthenticationPage()).isZero();
    assertThat(repository.lastAuthenticationSize()).isEqualTo(2);
    assertThat(page.totalElements()).isEqualTo(3);
    assertThat(page.totalPages()).isEqualTo(2);
    assertThat(page.items()).extracting(AuditEntry::sequence).containsExactly(5L, 3L);
    assertThat(page.items())
        .allMatch(item -> ("psn-" + ALICE_PERSON_ID).equals(item.personPseudonym()));
  }

  @Test
  void rejectsUnauthenticatedUser() {
    subject = Optional.empty();

    assertThatThrownBy(() -> useCase.list(0, 20)).isInstanceOf(AccessDeniedException.class);
    assertThat(auditLog.events())
        .singleElement()
        .satisfies(event -> {
          assertThat(event.eventType()).isEqualTo(AuditEventType.ACCESS_DENIED);
          assertThat(event.details()).containsEntry("reason", "UNAUTHENTICATED");
        });
  }

  @Test
  void rejectsDisabledAccount() {
    UserAccount disabled = UserAccount.create(ALICE_PERSON_ID, "subject-alice", Set.of()).disable();
    accounts.add(disabled);

    assertThatThrownBy(() -> useCase.list(0, 20)).isInstanceOf(AccessDeniedException.class);
    assertThat(repository.lastAuthenticationPseudonym()).isNull();
  }

  @Test
  void rejectsUnknownAccount() {
    assertThatThrownBy(() -> useCase.list(0, 20)).isInstanceOf(AccountNotFoundException.class);
  }

  @Test
  void rejectsInvalidPagination() {
    addAliceAndBobAccounts();

    assertThatThrownBy(() -> useCase.list(-1, 101))
        .isInstanceOf(AuditValidationException.class)
        .satisfies(exception ->
            assertThat(((AuditValidationException) exception).errors())
                .containsExactlyInAnyOrder(
                    new AuditFieldError("page", AuditFieldError.OUT_OF_RANGE),
                    new AuditFieldError("size", AuditFieldError.OUT_OF_RANGE)));
    assertThat(repository.lastAuthenticationPseudonym()).isNull();
  }
}
