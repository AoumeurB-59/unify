package fr.unify.identity.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import fr.unify.identity.application.DesignSystemThemeNotFoundException;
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
    jdbcTemplate.update(
        "update design_system_themes set is_default = false where key <> 'papier-encre' and is_default");
    jdbcTemplate.update(
        "update design_system_themes set is_default = true where key = 'papier-encre' and not is_default");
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
  void findsThemesByKeyAndDefaultTheme() {
    DesignSystemTheme ocean = adapter.findByKey("ocean").orElseThrow();
    assertThat(ocean.label()).isEqualTo("Océan");
    assertThat(ocean.builtIn()).isTrue();
    assertThat(ocean.isDefault()).isFalse();
    assertThat(adapter.findByKey("inconnu")).isEmpty();

    DesignSystemTheme defaultTheme = adapter.findDefault().orElseThrow();
    assertThat(defaultTheme.key()).isEqualTo("papier-encre");
    assertThat(defaultTheme.isDefault()).isTrue();
  }

  @Test
  void switchesTheSingleDefaultThemeInTwoUpdates() {
    jdbcTemplate.update(
        """
        insert into design_system_themes (key, label, built_in, is_default, config)
        values (?, ?, false, false, '{}'::jsonb)
        """,
        "00000000-0000-7000-8000-000000000004",
        "Thème importé");

    adapter.setDefault("00000000-0000-7000-8000-000000000004");

    assertThat(adapter.findDefault().orElseThrow().key())
        .isEqualTo("00000000-0000-7000-8000-000000000004");
    assertThat(adapter.findByKey("papier-encre").orElseThrow().isDefault()).isFalse();
    Integer defaults =
        jdbcTemplate.queryForObject(
            "select count(*) from design_system_themes where is_default", Integer.class);
    assertThat(defaults).isEqualTo(1);

    adapter.setDefault("ocean");

    assertThat(adapter.findDefault().orElseThrow().key()).isEqualTo("ocean");
    assertThat(adapter.findByKey("00000000-0000-7000-8000-000000000004").orElseThrow().isDefault())
        .isFalse();
    assertThat(adapter.findByKey("papier-encre").orElseThrow().isDefault()).isFalse();
  }

  @Test
  void rejectsSettingAnUnknownThemeDefaultWithoutClearingTheCurrentDefault() {
    assertThatThrownBy(() -> adapter.setDefault("inconnu"))
        .isInstanceOf(DesignSystemThemeNotFoundException.class);
    assertThat(adapter.findDefault().orElseThrow().key()).isEqualTo("papier-encre");
  }

  @Test
  void deletesAnyNonDefaultThemeByKeyAndReportsWhetherARowWasRemoved() {
    jdbcTemplate.update(
        """
        insert into design_system_themes (key, label, built_in, is_default, config)
        values (?, ?, false, false, '{}'::jsonb)
        """,
        "00000000-0000-7000-8000-000000000005",
        "Thème à supprimer");
    jdbcTemplate.update(
        """
        insert into design_system_themes (key, label, built_in, is_default, config)
        values (?, ?, true, false, '{}'::jsonb)
        """,
        "livre-temporaire",
        "Livré temporaire");
    try {
      assertThat(adapter.deleteByKey("00000000-0000-7000-8000-000000000005")).isTrue();
      assertThat(adapter.findByKey("00000000-0000-7000-8000-000000000005")).isEmpty();
      assertThat(adapter.deleteByKey("00000000-0000-7000-8000-000000000005")).isFalse();
      assertThat(adapter.deleteByKey("livre-temporaire")).isTrue();
      assertThat(adapter.findByKey("livre-temporaire")).isEmpty();
    } finally {
      jdbcTemplate.update("delete from design_system_themes where key = ?", "livre-temporaire");
    }
    assertThat(adapter.deleteByKey("inconnu")).isFalse();
    assertThat(adapter.deleteByKey("papier-encre")).isFalse();
    assertThat(adapter.findByKey("papier-encre")).isPresent();
    assertThat(adapter.findByKey("ocean")).isPresent();
  }

  @Test
  void refusesToDeleteAnImportedThemeThatIsDefault() {
    jdbcTemplate.update(
        "update design_system_themes set is_default = false where key = 'papier-encre'");
    jdbcTemplate.update(
        """
        insert into design_system_themes (key, label, built_in, is_default, config)
        values (?, ?, false, true, '{}'::jsonb)
        """,
        "00000000-0000-7000-8000-000000000006",
        "Importé par défaut");
    try {
      assertThat(adapter.deleteByKey("00000000-0000-7000-8000-000000000006")).isFalse();
      assertThat(adapter.findByKey("00000000-0000-7000-8000-000000000006")).isPresent();
    } finally {
      jdbcTemplate.update(
          "delete from design_system_themes where key = '00000000-0000-7000-8000-000000000006'");
    }
  }

  @Test
  void detectsStoredThemesReferencingAFontKeyInAnyTypographyField() {
    assertThat(adapter.referencesFontKey("manrope")).isFalse();
    jdbcTemplate.update(
        """
        insert into design_system_themes (key, label, built_in, is_default, config)
        values (?, ?, false, false, ?::jsonb)
        """,
        "00000000-0000-7000-8000-000000000007",
        "Thème valide",
        """
        {"schemaVersion": 1, "typography": {"latin": "manrope"}}
        """);
    assertThat(adapter.referencesFontKey("manrope")).isTrue();
    assertThat(adapter.referencesFontKey("man")).isFalse();
    jdbcTemplate.update(
        "delete from design_system_themes where key = ?", "00000000-0000-7000-8000-000000000007");

    jdbcTemplate.update(
        """
        insert into design_system_themes (key, label, built_in, is_default, config)
        values (?, ?, false, false, ?::jsonb)
        """,
        "00000000-0000-7000-8000-000000000008",
        "Thème invalide",
        """
        {"schemaVersion": 2, "typography": {"arabic": "manrope", "mono": "code"}}
        """);
    assertThat(adapter.referencesFontKey("manrope")).isTrue();
    assertThat(adapter.referencesFontKey("code")).isTrue();
    assertThat(adapter.referencesFontKey("inconnu")).isFalse();

    jdbcTemplate.update(
        """
        update design_system_themes
        set config = '{"typography": {"latin": 42}, "note": "manrope"}'::jsonb
        where key = '00000000-0000-7000-8000-000000000008'
        """);
    assertThat(adapter.referencesFontKey("manrope")).isFalse();
    assertThat(adapter.referencesFontKey("42")).isFalse();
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
