package fr.unify.identity.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class AuditEntryTest {

  private static final UUID ENTRY_ID = UUID.fromString("00000000-0000-0000-0000-000000000001");
  private static final Instant OCCURRED_AT = Instant.parse("2026-12-21T10:15:30Z");

  @Test
  void computesStableSha256ChainHashFromCanonicalFields() {
    AuditEntry entry =
        AuditEntry.create(
            ENTRY_ID,
            OCCURRED_AT,
            "system",
            AuditEventType.FIRST_ADMINISTRATOR_BOOTSTRAPPED,
            null,
            "corr-1",
            Map.of("email", "a@b.test"),
            null);

    assertThat(entry.hash())
        .isEqualTo("422fdaed1e3056a773f04eb9d6dd396077af40c8dfb8bd06630a7023d2bf5502");
    assertThat(entry.recalculateHash()).isEqualTo(entry.hash());
    assertThat(entry.previousHash()).isNull();
    assertThat(entry.sequence()).isZero();
  }

  @Test
  void chainsEachEntryToPreviousHash() {
    AuditEntry first =
        AuditEntry.create(
            UUID.randomUUID(),
            OCCURRED_AT,
            "system",
            AuditEventType.FIRST_ADMINISTRATOR_BOOTSTRAPPED,
            null,
            "corr-1",
            Map.of(),
            null);
    AuditEntry second =
        AuditEntry.create(
            UUID.randomUUID(),
            OCCURRED_AT.plusSeconds(1),
            "subject-user",
            AuditEventType.ACCESS_DENIED,
            "pseudonym-1",
            "corr-2",
            Map.of("reason", "MISSING_PERMISSION"),
            first.hash());

    assertThat(second.previousHash()).isEqualTo(first.hash());
    assertThat(second.hash()).isNotEqualTo(first.hash());
    assertThat(second.recalculateHash()).isEqualTo(second.hash());
  }

  @Test
  void hashingIsIndependentOfDetailInsertionOrder() {
    Map<String, String> ordered = new LinkedHashMap<>();
    ordered.put("a", "1");
    ordered.put("b", "2");
    Map<String, String> reversed = new LinkedHashMap<>();
    reversed.put("b", "2");
    reversed.put("a", "1");

    AuditEntry first =
        AuditEntry.create(
            ENTRY_ID,
            OCCURRED_AT,
            "actor",
            AuditEventType.ACCESS_DENIED,
            null,
            "corr",
            ordered,
            null);
    AuditEntry second =
        AuditEntry.create(
            ENTRY_ID,
            OCCURRED_AT,
            "actor",
            AuditEventType.ACCESS_DENIED,
            null,
            "corr",
            reversed,
            null);

    assertThat(second.hash()).isEqualTo(first.hash());
  }

  @Test
  void detectsAnyFieldModificationThroughHashRecomputation() {
    AuditEntry original =
        AuditEntry.create(
            ENTRY_ID,
            OCCURRED_AT,
            "system",
            AuditEventType.FIRST_ADMINISTRATOR_BOOTSTRAPPED,
            "pseudonym",
            "corr-1",
            Map.of("reason", "X"),
            null);

    assertThat(tampered(original, "actor", "intrus").recalculateHash())
        .isNotEqualTo(original.hash());
    assertThat(tampered(original, "eventType", AuditEventType.ACCESS_DENIED).recalculateHash())
        .isNotEqualTo(original.hash());
    assertThat(
            AuditEntry.reconstitute(
                    original.id(),
                    original.sequence(),
                    original.occurredAt(),
                    original.actor(),
                    original.eventType(),
                    "autre-pseudonyme",
                    original.correlationId(),
                    original.details(),
                    original.previousHash(),
                    original.hash())
                .recalculateHash())
        .isNotEqualTo(original.hash());
    assertThat(
            AuditEntry.reconstitute(
                    original.id(),
                    original.sequence(),
                    original.occurredAt(),
                    original.actor(),
                    original.eventType(),
                    original.personPseudonym(),
                    "autre-correlation",
                    original.details(),
                    original.previousHash(),
                    original.hash())
                .recalculateHash())
        .isNotEqualTo(original.hash());
    assertThat(
            AuditEntry.reconstitute(
                    original.id(),
                    original.sequence(),
                    original.occurredAt().plusSeconds(1),
                    original.actor(),
                    original.eventType(),
                    original.personPseudonym(),
                    original.correlationId(),
                    original.details(),
                    original.previousHash(),
                    original.hash())
                .recalculateHash())
        .isNotEqualTo(original.hash());
    assertThat(
            AuditEntry.reconstitute(
                    original.id(),
                    original.sequence(),
                    original.occurredAt(),
                    original.actor(),
                    original.eventType(),
                    original.personPseudonym(),
                    original.correlationId(),
                    Map.of("reason", "Y"),
                    original.previousHash(),
                    original.hash())
                .recalculateHash())
        .isNotEqualTo(original.hash());
    assertThat(
            AuditEntry.reconstitute(
                    original.id(),
                    original.sequence(),
                    original.occurredAt(),
                    original.actor(),
                    original.eventType(),
                    original.personPseudonym(),
                    original.correlationId(),
                    original.details(),
                    "0".repeat(64),
                    original.hash())
                .recalculateHash())
        .isNotEqualTo(original.hash());
  }

  @Test
  void rejectsBlankMandatoryFields() {
    assertThatThrownBy(() ->
            AuditEntry.create(
                ENTRY_ID,
                OCCURRED_AT,
                " ",
                AuditEventType.ACCESS_DENIED,
                null,
                "corr",
                Map.of(),
                null))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("actor");
    assertThatThrownBy(() ->
            AuditEntry.create(
                ENTRY_ID,
                OCCURRED_AT,
                "actor",
                AuditEventType.ACCESS_DENIED,
                null,
                "",
                Map.of(),
                null))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("correlationId");
  }

  private static AuditEntry tampered(AuditEntry entry, String field, Object value) {
    return new AuditEntry(
        entry.id(),
        entry.sequence(),
        entry.occurredAt(),
        field.equals("actor") ? (String) value : entry.actor(),
        field.equals("eventType") ? (AuditEventType) value : entry.eventType(),
        entry.personPseudonym(),
        entry.correlationId(),
        entry.details(),
        entry.previousHash(),
        entry.hash());
  }
}
