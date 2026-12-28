package fr.unify.identity.infrastructure.persistence;

import fr.unify.identity.application.DesignSystemThemeNotFoundException;
import fr.unify.identity.application.DesignSystemThemeRepository;
import fr.unify.identity.application.ThemeLabelAlreadyExistsException;
import fr.unify.identity.domain.DesignSystemTheme;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

/**
 * Adaptateur JDBC du catalogue des thèmes du design system (table {@code design_system_themes},
 * migration V18). La configuration JSONB est lue en texte JSON et reconstruite dans le domaine.
 */
@Repository
public class JdbcDesignSystemThemeRepositoryAdapter implements DesignSystemThemeRepository {

  private static final String SELECT_COLUMNS =
      "select key, label, built_in, is_default, config::text as config from design_system_themes";
  private static final RowMapper<DesignSystemTheme> ROW_MAPPER =
      (resultSet, rowNumber) ->
          new DesignSystemTheme(
              resultSet.getString("key"),
              resultSet.getString("label"),
              resultSet.getBoolean("built_in"),
              resultSet.getBoolean("is_default"),
              resultSet.getString("config"));

  private final JdbcTemplate jdbcTemplate;

  public JdbcDesignSystemThemeRepositoryAdapter(JdbcTemplate jdbcTemplate) {
    this.jdbcTemplate = Objects.requireNonNull(jdbcTemplate, "jdbcTemplate");
  }

  @Override
  public List<DesignSystemTheme> findAll() {
    return jdbcTemplate.query(
        SELECT_COLUMNS + " order by built_in desc, lower(label), key", ROW_MAPPER);
  }

  @Override
  public Optional<DesignSystemTheme> findByKey(String key) {
    Objects.requireNonNull(key, "key");
    return jdbcTemplate.query(SELECT_COLUMNS + " where key = ?", ROW_MAPPER, key).stream()
        .findFirst();
  }

  @Override
  public Optional<DesignSystemTheme> findDefault() {
    return jdbcTemplate.query(SELECT_COLUMNS + " where is_default", ROW_MAPPER).stream()
        .findFirst();
  }

  @Override
  public boolean existsByLabelIgnoreCase(String label) {
    Objects.requireNonNull(label, "label");
    Boolean exists =
        jdbcTemplate.queryForObject(
            "select exists(select 1 from design_system_themes where lower(label) = lower(?))",
            Boolean.class,
            label);
    return Boolean.TRUE.equals(exists);
  }

  @Override
  public boolean referencesFontKey(String fontKey) {
    Objects.requireNonNull(fontKey, "fontKey");
    Boolean exists =
        jdbcTemplate.queryForObject(
            """
            select exists(
              select 1 from design_system_themes
              where (jsonb_typeof(config #> '{typography,latin}') = 'string'
                     and config #>> '{typography,latin}' = ?)
                 or (jsonb_typeof(config #> '{typography,arabic}') = 'string'
                     and config #>> '{typography,arabic}' = ?)
                 or (jsonb_typeof(config #> '{typography,mono}') = 'string'
                     and config #>> '{typography,mono}' = ?)
            )
            """,
            Boolean.class,
            fontKey,
            fontKey,
            fontKey);
    return Boolean.TRUE.equals(exists);
  }

  @Override
  public void save(DesignSystemTheme theme) {
    Objects.requireNonNull(theme, "theme");
    try {
      jdbcTemplate.update(
          """
          insert into design_system_themes (key, label, built_in, is_default, config)
          values (?, ?, ?, ?, ?::jsonb)
          """,
          theme.key(),
          theme.label(),
          theme.builtIn(),
          theme.isDefault(),
          theme.config());
    } catch (DuplicateKeyException exception) {
      throw new ThemeLabelAlreadyExistsException(theme.label());
    }
  }

  @Override
  public void setDefault(String key) {
    Objects.requireNonNull(key, "key");
    Boolean exists =
        jdbcTemplate.queryForObject(
            "select exists(select 1 from design_system_themes where key = ?)", Boolean.class, key);
    if (!Boolean.TRUE.equals(exists)) {
      throw new DesignSystemThemeNotFoundException(key);
    }
    jdbcTemplate.update(
        "update design_system_themes set is_default = false where is_default and key <> ?", key);
    int updated =
        jdbcTemplate.update("update design_system_themes set is_default = true where key = ?", key);
    if (updated == 0) {
      throw new DesignSystemThemeNotFoundException(key);
    }
  }

  @Override
  public boolean deleteByKey(String key) {
    Objects.requireNonNull(key, "key");
    return jdbcTemplate.update(
            "delete from design_system_themes"
                + " where key = ? and built_in = false and is_default = false",
            key)
        > 0;
  }
}
