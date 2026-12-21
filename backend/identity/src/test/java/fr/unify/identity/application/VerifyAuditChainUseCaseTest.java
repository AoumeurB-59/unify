package fr.unify.identity.application;

import static org.assertj.core.api.Assertions.assertThat;

import fr.unify.identity.domain.AuditEntry;
import fr.unify.identity.domain.AuditEventType;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class VerifyAuditChainUseCaseTest {

  private static final Instant T0 = Instant.parse("2026-12-21T10:00:00Z");
  private final FakeAuditLogRepository repository = new FakeAuditLogRepository();
  private final VerifyAuditChainUseCase useCase = new VerifyAuditChainUseCase(repository);

  @Test
  void reportsEmptyChainAsValid() {
    AuditChainVerification result = useCase.verify();

    assertThat(result.valid()).isTrue();
    assertThat(result.checkedEntries()).isZero();
    assertThat(result.brokenSequence()).isNull();
  }

  @Test
  void acceptsValidHashChain() {
    AuditEntry first = entry(1, null, "system", "corr-1", Map.of());
    AuditEntry second = entry(2, first.hash(), "subject", "corr-2", Map.of("reason", "X"));
    repository.add(first);
    repository.add(second);

    AuditChainVerification result = useCase.verify();

    assertThat(result.valid()).isTrue();
    assertThat(result.checkedEntries()).isEqualTo(2);
  }

  @Test
  void identifiesEntryWhoseContentWasAltered() {
    AuditEntry first = entry(1, null, "system", "corr-1", Map.of());
    AuditEntry second = entry(2, first.hash(), "subject", "corr-2", Map.of("reason", "X"));
    AuditEntry third = entry(3, second.hash(), "subject", "corr-3", Map.of("reason", "Y"));
    AuditEntry tampered =
        AuditEntry.reconstitute(
            second.id(),
            second.sequence(),
            second.occurredAt(),
            "intrus",
            second.eventType(),
            second.personPseudonym(),
            second.correlationId(),
            second.details(),
            second.previousHash(),
            second.hash());
    repository.add(first);
    repository.add(tampered);
    repository.add(third);

    AuditChainVerification result = useCase.verify();

    assertThat(result.valid()).isFalse();
    assertThat(result.checkedEntries()).isEqualTo(1);
    assertThat(result.brokenSequence()).isEqualTo(2);
    assertThat(result.brokenEntryId()).isEqualTo(second.id());
    assertThat(result.reason()).contains("entry_hash");
  }

  @Test
  void identifiesEntryWhoseLinkToPreviousWasBroken() {
    AuditEntry first = entry(1, null, "system", "corr-1", Map.of());
    AuditEntry second = entry(2, "0".repeat(64), "subject", "corr-2", Map.of());
    repository.add(first);
    repository.add(second);

    AuditChainVerification result = useCase.verify();

    assertThat(result.valid()).isFalse();
    assertThat(result.brokenSequence()).isEqualTo(2);
    assertThat(result.reason()).contains("previous_hash");
  }

  @Test
  void detectsFirstEntryThatDeclaresAPreviousHash() {
    AuditEntry first = entry(1, "a".repeat(64), "system", "corr-1", Map.of());
    repository.add(first);

    AuditChainVerification result = useCase.verify();

    assertThat(result.valid()).isFalse();
    assertThat(result.brokenSequence()).isEqualTo(1);
    assertThat(result.reason()).contains("previous_hash");
  }

  private static AuditEntry entry(
      long sequence,
      String previousHash,
      String actor,
      String correlation,
      Map<String, String> details) {
    AuditEntry created =
        AuditEntry.create(
            UUID.nameUUIDFromBytes(("entry-" + sequence).getBytes()),
            T0.plusSeconds(sequence),
            actor,
            AuditEventType.ACCESS_DENIED,
            "psn",
            correlation,
            details,
            previousHash);
    return created.withSequence(sequence);
  }
}
