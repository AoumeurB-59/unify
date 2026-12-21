package fr.unify.identity.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import fr.unify.identity.application.PermissionMatrixChangePage;
import fr.unify.identity.domain.PermissionMatrixChange;
import fr.unify.identity.domain.Profile;
import fr.unify.shared.domain.Permission;
import fr.unify.shared.domain.PermissionAction;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@Testcontainers
class JdbcPermissionMatrixChangeRepositoryAdapterTest {

  private static final Instant T0 = Instant.parse("2026-12-21T10:00:00Z");
  private static final Instant T1 = Instant.parse("2026-12-21T11:00:00Z");
  private static final Instant T2 = Instant.parse("2026-12-21T12:00:00Z");
  private static final Permission PERSON_READ =
      new Permission("person", "person", PermissionAction.READ);
  private static final Permission PERSON_CREATE =
      new Permission("person", "person", PermissionAction.CREATE);

  @Container
  static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:17-alpine");

  private static JdbcTemplate jdbcTemplate;
  private static JdbcPermissionMatrixChangeRepositoryAdapter adapter;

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
    adapter = new JdbcPermissionMatrixChangeRepositoryAdapter(jdbcTemplate);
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
  void clearHistory() {
    jdbcTemplate.execute("truncate table permission_matrix_changes restart identity");
  }

  @Test
  void returnsEmptyPageWhenHistoryIsEmpty() {
    PermissionMatrixChangePage page = adapter.search(0, 20);

    assertThat(page.items()).isEmpty();
    assertThat(page.totalElements()).isZero();
    assertThat(page.totalPages()).isZero();
    assertThat(adapter.findAllOrderedBySequence()).isEmpty();
  }

  @Test
  void appendsChangesAndReadsThemBack() {
    PermissionMatrixChange first =
        PermissionMatrixChange.create(
            UUID.randomUUID(),
            T0.plusNanos(123_456_000),
            "subject-admin",
            "psn-1",
            Profile.INTERVENANT,
            PERSON_READ,
            false,
            true);
    PermissionMatrixChange second =
        PermissionMatrixChange.create(
            UUID.randomUUID(),
            T1.plusNanos(789_000_000),
            "subject-other",
            "psn-2",
            Profile.ADMINISTRATEUR,
            PERSON_CREATE,
            true,
            false);

    PermissionMatrixChange storedFirst = adapter.append(first);
    PermissionMatrixChange storedSecond = adapter.append(second);

    assertThat(storedFirst.sequence()).isEqualTo(1L);
    assertThat(storedSecond.sequence()).isEqualTo(2L);
    List<PermissionMatrixChange> all = adapter.findAllOrderedBySequence();
    assertThat(all).extracting(PermissionMatrixChange::sequence).containsExactly(1L, 2L);
    assertThat(all.get(0))
        .satisfies(change -> {
          assertThat(change.id()).isEqualTo(first.id());
          assertThat(change.occurredAt()).isEqualTo(first.occurredAt());
          assertThat(change.actor()).isEqualTo("subject-admin");
          assertThat(change.personPseudonym()).isEqualTo("psn-1");
          assertThat(change.profile()).isEqualTo(Profile.INTERVENANT);
          assertThat(change.permission()).isEqualTo(PERSON_READ);
          assertThat(change.grantedBefore()).isFalse();
          assertThat(change.grantedAfter()).isTrue();
        });
    assertThat(all.get(1))
        .satisfies(change -> {
          assertThat(change.profile()).isEqualTo(Profile.ADMINISTRATEUR);
          assertThat(change.permission()).isEqualTo(PERSON_CREATE);
          assertThat(change.grantedBefore()).isTrue();
          assertThat(change.grantedAfter()).isFalse();
        });
  }

  @Test
  void searchesPagesNewestFirst() {
    append(T0, Profile.INTERVENANT, PERSON_READ, false, true);
    append(T1, Profile.ADMINISTRATEUR, PERSON_CREATE, true, false);
    append(T2, Profile.ELEVE_ADHERENT, PERSON_READ, false, true);

    PermissionMatrixChangePage firstPage = adapter.search(0, 2);

    assertThat(firstPage.items())
        .extracting(PermissionMatrixChange::sequence)
        .containsExactly(3L, 2L);
    assertThat(firstPage.page()).isZero();
    assertThat(firstPage.size()).isEqualTo(2);
    assertThat(firstPage.totalElements()).isEqualTo(3);
    assertThat(firstPage.totalPages()).isEqualTo(2);
    PermissionMatrixChangePage secondPage = adapter.search(1, 2);
    assertThat(secondPage.items()).extracting(PermissionMatrixChange::sequence).containsExactly(1L);
  }

  private static PermissionMatrixChange append(
      Instant occurredAt, Profile profile, Permission permission, boolean before, boolean after) {
    return adapter.append(
        PermissionMatrixChange.create(
            UUID.randomUUID(),
            occurredAt,
            "subject-admin",
            "psn-1",
            profile,
            permission,
            before,
            after));
  }
}
