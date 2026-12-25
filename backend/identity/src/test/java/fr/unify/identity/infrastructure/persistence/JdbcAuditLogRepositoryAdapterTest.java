package fr.unify.identity.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import fr.unify.identity.application.AuditLogQuery;
import fr.unify.identity.application.AuditPageResult;
import fr.unify.identity.application.AuditPersonSearch;
import fr.unify.identity.domain.AuditEntry;
import fr.unify.identity.domain.AuditEventType;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.containers.PostgreSQLContainer;

class JdbcAuditLogRepositoryAdapterTest {

  private static final Instant T0 = Instant.parse("2026-12-21T10:00:00Z");
  private static final Instant T1 = Instant.parse("2026-12-21T11:00:00Z");
  private static final Instant T2 = Instant.parse("2026-12-21T12:00:00Z");

  static final PostgreSQLContainer<?> POSTGRES = SharedIdentityPostgres.POSTGRES;

  private static JdbcTemplate jdbcTemplate;
  private static JdbcAuditLogRepositoryAdapter adapter;

  @BeforeAll
  static void setUpDatabase() {
    Flyway.configure()
        .dataSource(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword())
        .locations("filesystem:" + migrationsDirectory())
        .load()
        .migrate();
    jdbcTemplate =
        new JdbcTemplate(
            new DriverManagerDataSource(
                POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword()));
    adapter = new JdbcAuditLogRepositoryAdapter(jdbcTemplate);
  }

  private static Path migrationsDirectory() {
    Path current = Path.of("").toAbsolutePath();
    while (current != null) {
      Path candidate = current.resolve("backend/app/src/main/resources/db/migration");
      if (Files.isDirectory(candidate)) {
        return candidate;
      }
      current = current.getParent();
    }
    throw new IllegalStateException("Répertoire des migrations Flyway introuvable");
  }

  @BeforeEach
  void clearJournal() {
    jdbcTemplate.execute("truncate table audit_logs restart identity");
  }

  @Test
  void returnsEmptyResultsWhenJournalIsEmpty() {
    assertThat(adapter.findLast()).isEmpty();
    assertThat(adapter.findAllOrderedBySequence()).isEmpty();
    assertThat(adapter.search(new AuditLogQuery(0, 20, null, null, null, null)).totalElements())
        .isZero();
  }

  @Test
  void appendsChainedEntriesAndReadsThemBackWithDetails() {
    AuditEntry first =
        AuditEntry.create(
            UUID.randomUUID(),
            T0.plusNanos(123_456_000),
            "system",
            AuditEventType.FIRST_ADMINISTRATOR_BOOTSTRAPPED,
            null,
            "trace-1",
            Map.of(),
            null);
    AuditEntry second =
        AuditEntry.create(
            UUID.randomUUID(),
            T1.plusNanos(789_000_000),
            "subject",
            AuditEventType.ACCESS_DENIED,
            "psn-1",
            "trace-2",
            Map.of("reason", "MISSING_PERMISSION", "permission", "person/person/READ"),
            first.hash());

    AuditEntry storedFirst = adapter.append(first);
    AuditEntry storedSecond = adapter.append(second);

    assertThat(storedFirst.sequence()).isEqualTo(1L);
    assertThat(storedSecond.sequence()).isEqualTo(2L);
    assertThat(adapter.findLast())
        .get()
        .satisfies(last -> {
          assertThat(last.id()).isEqualTo(second.id());
          assertThat(last.sequence()).isEqualTo(2L);
          assertThat(last.occurredAt()).isEqualTo(second.occurredAt());
          assertThat(last.actor()).isEqualTo("subject");
          assertThat(last.eventType()).isEqualTo(AuditEventType.ACCESS_DENIED);
          assertThat(last.personPseudonym()).isEqualTo("psn-1");
          assertThat(last.correlationId()).isEqualTo("trace-2");
          assertThat(last.details())
              .containsEntry("reason", "MISSING_PERMISSION")
              .containsEntry("permission", "person/person/READ");
          assertThat(last.previousHash()).isEqualTo(storedFirst.hash());
          assertThat(last.hash()).isEqualTo(second.hash());
          assertThat(last.recalculateHash()).isEqualTo(last.hash());
        });
    List<AuditEntry> all = adapter.findAllOrderedBySequence();
    assertThat(all).extracting(AuditEntry::sequence).containsExactly(1L, 2L);
    assertThat(all.get(0).details()).isEmpty();
    assertThat(all.get(0).personPseudonym()).isNull();
    assertThat(all.get(0).previousHash()).isNull();
  }

  @Test
  void searchesWithPeriodTypePersonAndPaginationFilters() {
    AuditEntry e1 =
        appendEntry(T0, AuditEventType.ACCESS_DENIED, "psn-a", Map.of("reason", "FIRST"), null);
    AuditEntry e2 =
        appendEntry(T1, AuditEventType.FIRST_ADMINISTRATOR_BOOTSTRAPPED, null, Map.of(), e1.hash());
    AuditEntry e3 =
        appendEntry(
            T2, AuditEventType.ACCESS_DENIED, "psn-b", Map.of("reason", "THIRD"), e2.hash());

    AuditPageResult firstPage = adapter.search(new AuditLogQuery(0, 2, null, null, null, null));
    assertThat(firstPage.items()).extracting(AuditEntry::sequence).containsExactly(3L, 2L);
    assertThat(firstPage.totalElements()).isEqualTo(3);
    assertThat(firstPage.totalPages()).isEqualTo(2);
    assertThat(firstPage.page()).isZero();
    assertThat(firstPage.size()).isEqualTo(2);

    AuditPageResult secondPage = adapter.search(new AuditLogQuery(1, 2, null, null, null, null));
    assertThat(secondPage.items()).extracting(AuditEntry::sequence).containsExactly(1L);
    assertThat(secondPage.totalPages()).isEqualTo(2);

    assertThat(adapter.search(new AuditLogQuery(0, 20, T1, null, null, null)).items())
        .extracting(AuditEntry::sequence)
        .containsExactly(3L, 2L);
    assertThat(adapter.search(new AuditLogQuery(0, 20, null, T2, null, null)).items())
        .extracting(AuditEntry::sequence)
        .containsExactly(2L, 1L);
    assertThat(adapter.search(new AuditLogQuery(0, 20, T1, T2, null, null)).items())
        .extracting(AuditEntry::sequence)
        .containsExactly(2L);
    assertThat(
            adapter
                .search(new AuditLogQuery(0, 20, null, null, AuditEventType.ACCESS_DENIED, null))
                .items())
        .extracting(AuditEntry::sequence)
        .containsExactly(3L, 1L);
    assertThat(adapter.search(new AuditLogQuery(0, 20, null, null, null, "psn-b")).items())
        .extracting(AuditEntry::sequence)
        .containsExactly(3L);
    assertThat(
            adapter
                .search(new AuditLogQuery(0, 20, null, null, AuditEventType.ACCESS_DENIED, "psn-a"))
                .items())
        .extracting(AuditEntry::sequence)
        .containsExactly(1L);
    assertThat(
            adapter
                .search(new AuditLogQuery(0, 20, T1, null, AuditEventType.ACCESS_DENIED, null))
                .items())
        .extracting(AuditEntry::sequence)
        .containsExactly(3L);
    AuditPageResult empty = adapter.search(new AuditLogQuery(0, 20, null, null, null, "inconnu"));
    assertThat(empty.items()).isEmpty();
    assertThat(empty.totalElements()).isZero();
    assertThat(empty.totalPages()).isZero();
    assertThat(e3.sequence()).isEqualTo(3L);
  }

  @Test
  void readsNullJsonbDetailsAsEmptyMap() {
    jdbcTemplate.update(
        """
        insert into audit_logs
          (occurred_at, actor, event_type, correlation_id, details, entry_hash)
        values (?, 'system', 'ACCESS_DENIED', 'corr', 'null'::jsonb, ?)
        """,
        java.time.OffsetDateTime.ofInstant(T0, java.time.ZoneOffset.UTC),
        "0".repeat(64));

    List<AuditEntry> entries = adapter.findAllOrderedBySequence();

    assertThat(entries).singleElement().satisfies(entry -> assertThat(entry.details()).isEmpty());
  }

  @Test
  void searchesAuthenticationEventsOfOnePersonNewestFirstWithPagination() {
    AuditEntry e1 =
        appendEntry(T0, AuditEventType.LOGIN_SUCCEEDED, "psn-a", Map.of("eventId", "1"), null);
    AuditEntry e2 =
        appendEntry(
            T1, AuditEventType.ACCESS_DENIED, "psn-a", Map.of("reason", "NO_ACCOUNT"), e1.hash());
    AuditEntry e3 =
        appendEntry(T2, AuditEventType.LOGIN_FAILED, "psn-a", Map.of("eventId", "2"), e2.hash());
    AuditEntry e4 =
        appendEntry(
            T2.plusSeconds(1),
            AuditEventType.LOGIN_SUCCEEDED,
            "psn-b",
            Map.of("eventId", "3"),
            e3.hash());

    AuditPageResult firstPage = adapter.searchAuthenticationEvents("psn-a", 0, 1);
    AuditPageResult secondPage = adapter.searchAuthenticationEvents("psn-a", 1, 1);
    AuditPageResult other = adapter.searchAuthenticationEvents("psn-b", 0, 10);

    assertThat(firstPage.totalElements()).isEqualTo(2);
    assertThat(firstPage.totalPages()).isEqualTo(2);
    assertThat(firstPage.items()).extracting(AuditEntry::sequence).containsExactly(e3.sequence());
    assertThat(secondPage.items()).extracting(AuditEntry::sequence).containsExactly(e1.sequence());
    assertThat(other.items()).extracting(AuditEntry::sequence).containsExactly(e4.sequence());
  }

  @Test
  void acquiresAppendLockAndAllowsSubsequentAppend() {
    adapter.lockForAppend();

    AuditEntry stored = appendEntry(T0, AuditEventType.ACCESS_DENIED, null, Map.of(), null);

    assertThat(stored.sequence()).isEqualTo(1L);
    assertThat(adapter.findLast()).isPresent();
  }

  @Test
  void searchesByActorSubjectsOrPersonPseudonymsAndRejectsEmptySearchMatches() {
    AuditEntry first =
        appendEntry(
            T0,
            "subject-a",
            AuditEventType.ACCESS_DENIED,
            "psn-1",
            Map.of("reason", "FIRST"),
            null);
    AuditEntry second =
        appendEntry(
            T1,
            "subject-b",
            AuditEventType.ACCESS_DENIED,
            "psn-2",
            Map.of("reason", "SECOND"),
            first.hash());
    AuditEntry third =
        appendEntry(
            T2,
            "system",
            AuditEventType.ACCESS_DENIED,
            "psn-1",
            Map.of("reason", "THIRD"),
            second.hash());

    assertThat(
            adapter
                .search(
                    new AuditLogQuery(
                        0,
                        20,
                        null,
                        null,
                        null,
                        null,
                        new AuditPersonSearch(Set.of("subject-a"), Set.of())))
                .items())
        .extracting(AuditEntry::sequence)
        .containsExactly(first.sequence());

    assertThat(
            adapter
                .search(
                    new AuditLogQuery(
                        0,
                        20,
                        null,
                        null,
                        null,
                        null,
                        new AuditPersonSearch(Set.of(), Set.of("psn-1"))))
                .items())
        .extracting(AuditEntry::sequence)
        .containsExactly(third.sequence(), first.sequence());

    assertThat(
            adapter
                .search(
                    new AuditLogQuery(
                        0,
                        20,
                        null,
                        null,
                        null,
                        null,
                        new AuditPersonSearch(Set.of("subject-b"), Set.of("psn-1"))))
                .items())
        .extracting(AuditEntry::sequence)
        .containsExactly(third.sequence(), second.sequence(), first.sequence());

    AuditPageResult noMatch =
        adapter.search(
            new AuditLogQuery(
                0, 20, null, null, null, null, new AuditPersonSearch(Set.of(), Set.of())));
    assertThat(noMatch.items()).isEmpty();
    assertThat(noMatch.totalElements()).isZero();
    assertThat(noMatch.totalPages()).isZero();
  }

  private static AuditEntry appendEntry(
      Instant occurredAt,
      AuditEventType eventType,
      String pseudonym,
      Map<String, String> details,
      String previousHash) {
    return appendEntry(occurredAt, "subject", eventType, pseudonym, details, previousHash);
  }

  private static AuditEntry appendEntry(
      Instant occurredAt,
      String actor,
      AuditEventType eventType,
      String pseudonym,
      Map<String, String> details,
      String previousHash) {
    AuditEntry created =
        AuditEntry.create(
            UUID.randomUUID(),
            occurredAt,
            actor,
            eventType,
            pseudonym,
            "corr-" + occurredAt,
            details,
            previousHash);
    return adapter.append(created);
  }
}
