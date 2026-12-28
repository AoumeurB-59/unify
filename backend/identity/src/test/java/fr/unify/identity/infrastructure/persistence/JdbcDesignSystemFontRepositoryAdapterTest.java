package fr.unify.identity.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import fr.unify.identity.application.FontKeyAlreadyExistsException;
import fr.unify.identity.application.FontLabelAlreadyExistsException;
import fr.unify.identity.domain.DesignSystemFont;
import fr.unify.identity.domain.DesignSystemFontFile;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.containers.PostgreSQLContainer;

class JdbcDesignSystemFontRepositoryAdapterTest {

  static final PostgreSQLContainer<?> POSTGRES = SharedIdentityPostgres.POSTGRES;
  private static final byte[] CONTENT = "wOF2-content".getBytes(StandardCharsets.ISO_8859_1);
  private static final String SHA256 =
      "0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef";

  private static JdbcTemplate jdbcTemplate;
  private static JdbcDesignSystemFontRepositoryAdapter adapter;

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
    adapter = new JdbcDesignSystemFontRepositoryAdapter(jdbcTemplate);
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
  void removeFonts() {
    jdbcTemplate.update("delete from design_system_fonts");
  }

  @Test
  void savesReadsListsAndServesTheStoredFontContent() {
    DesignSystemFont font =
        new DesignSystemFont("manrope", "Manrope", "latin", SHA256, CONTENT.length);

    adapter.save(font, CONTENT);

    assertThat(adapter.existsByKey("manrope")).isTrue();
    assertThat(adapter.existsByKey("inconnu")).isFalse();
    assertThat(adapter.existsByLabelIgnoreCase("MANROPE")).isTrue();
    assertThat(adapter.existsByLabelIgnoreCase("inconnu")).isFalse();
    assertThat(adapter.findAll()).containsExactly(font);
    assertThat(adapter.findByKey("manrope")).contains(font);
    assertThat(adapter.findByKey("inconnu")).isEmpty();
    DesignSystemFontFile file = adapter.findFileByKey("manrope").orElseThrow();
    assertThat(file.font()).isEqualTo(font);
    assertThat(file.content()).isEqualTo(CONTENT);
    assertThat(adapter.findFileByKey("inconnu")).isEmpty();

    assertThat(adapter.deleteByKey("manrope")).isTrue();
    assertThat(adapter.existsByKey("manrope")).isFalse();
    assertThat(adapter.findByKey("manrope")).isEmpty();
    assertThat(adapter.findFileByKey("manrope")).isEmpty();
    assertThat(adapter.deleteByKey("manrope")).isFalse();
    assertThat(adapter.deleteByKey("inconnu")).isFalse();
  }

  @Test
  void mapsDuplicateKeyAndDuplicateLabelConstraintsToDistinctExceptions() {
    DesignSystemFont font =
        new DesignSystemFont("manrope", "Manrope", "latin", SHA256, CONTENT.length);
    adapter.save(font, CONTENT);

    assertThatThrownBy(() ->
            adapter.save(
                new DesignSystemFont("manrope", "Autre libellé", "latin", SHA256, CONTENT.length),
                CONTENT))
        .isInstanceOf(FontKeyAlreadyExistsException.class);
    assertThatThrownBy(() ->
            adapter.save(
                new DesignSystemFont("autre", "MANROPE", "latin", SHA256, CONTENT.length), CONTENT))
        .isInstanceOf(FontLabelAlreadyExistsException.class);
    assertThat(adapter.findAll()).containsExactly(font);
  }
}
