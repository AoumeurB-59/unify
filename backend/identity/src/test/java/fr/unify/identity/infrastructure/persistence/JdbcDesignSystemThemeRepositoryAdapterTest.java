package fr.unify.identity.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import fr.unify.identity.application.ThemeLabelAlreadyExistsException;
import fr.unify.identity.domain.DesignSystemTheme;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.containers.PostgreSQLContainer;

class JdbcDesignSystemThemeRepositoryAdapterTest {

  static final PostgreSQLContainer<?> POSTGRES = SharedIdentityPostgres.POSTGRES;

  private static JdbcTemplate jdbcTemplate;
  private static JdbcDesignSystemThemeRepositoryAdapter adapter;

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
    adapter = new JdbcDesignSystemThemeRepositoryAdapter(jdbcTemplate);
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
  @AfterEach
  void removeImportedThemes() {
    jdbcTemplate.update("delete from design_system_themes where built_in = false");
  }

  @Test
  void readsSeededBuiltInThemesOrderedByLabel() {
    List<DesignSystemTheme> themes = adapter.findAll();

    assertThat(themes)
        .extracting(DesignSystemTheme::key)
        .containsExactly("amethyste", "foret", "ocean", "papier-encre");
    DesignSystemTheme papier = themes.getLast();
    assertThat(papier.label()).isEqualTo("Papier & Encre");
    assertThat(papier.builtIn()).isTrue();
    assertThat(papier.isDefault()).isTrue();
    assertThat(papier.config()).isEqualTo("{}");
    assertThat(themes.get(0).isDefault()).isFalse();
    assertThat(themes.get(0).config()).contains("\"schemaVersion\": 1");
  }

  @Test
  void returnsImportedThemesAfterBuiltInOnesAndReadsTheirJsonConfig() {
    jdbcTemplate.update(
        """
        insert into design_system_themes (key, label, built_in, is_default, config)
        values (?, ?, false, false, ?::jsonb)
        """,
        "00000000-0000-7000-8000-000000000001",
        "Aaa importé",
        """
        {"schemaVersion": 1, "shape": {"radius": 1}}
        """);

    List<DesignSystemTheme> themes = adapter.findAll();

    assertThat(themes).hasSize(5);
    DesignSystemTheme imported = themes.getLast();
    assertThat(imported.key()).isEqualTo("00000000-0000-7000-8000-000000000001");
    assertThat(imported.label()).isEqualTo("Aaa importé");
    assertThat(imported.builtIn()).isFalse();
    assertThat(imported.isDefault()).isFalse();
    assertThat(imported.config()).contains("\"radius\": 1");
  }

  @Test
  void savesAnImportedThemeInJsonbAndDetectsDuplicateLabelsIgnoringCase() {
    DesignSystemTheme theme =
        new DesignSystemTheme(
            "00000000-0000-7000-8000-000000000002",
            "Thème Perso",
            false,
            false,
            """
            {"schemaVersion": 1, "shape": {"radius": 1}}
            """);

    assertThat(adapter.existsByLabelIgnoreCase("thème perso")).isFalse();
    assertThat(adapter.existsByLabelIgnoreCase("OCÉAN")).isTrue();

    adapter.save(theme);

    assertThat(adapter.existsByLabelIgnoreCase("THÈME PERSO")).isTrue();
    DesignSystemTheme stored =
        adapter.findAll().stream()
            .filter(item -> item.key().equals(theme.key()))
            .findFirst()
            .orElseThrow();
    assertThat(stored.label()).isEqualTo("Thème Perso");
    assertThat(stored.builtIn()).isFalse();
    assertThat(stored.isDefault()).isFalse();
    assertThat(stored.config()).contains("\"schemaVersion\": 1");
    assertThatThrownBy(() ->
            adapter.save(
                new DesignSystemTheme(
                    "00000000-0000-7000-8000-000000000003", "THÈME PERSO", false, false, "{}")))
        .isInstanceOf(ThemeLabelAlreadyExistsException.class);
  }
}
