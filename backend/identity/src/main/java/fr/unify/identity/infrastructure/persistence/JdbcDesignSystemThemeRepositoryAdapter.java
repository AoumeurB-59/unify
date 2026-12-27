package fr.unify.identity.infrastructure.persistence;

import fr.unify.identity.application.DesignSystemThemeRepository;
import fr.unify.identity.application.ThemeLabelAlreadyExistsException;
import fr.unify.identity.domain.DesignSystemTheme;
import java.util.List;
import java.util.Objects;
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
        """
        select key, label, built_in, is_default, config::text as config
        from design_system_themes
        order by built_in desc, lower(label), key
        """,
        ROW_MAPPER);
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
}
