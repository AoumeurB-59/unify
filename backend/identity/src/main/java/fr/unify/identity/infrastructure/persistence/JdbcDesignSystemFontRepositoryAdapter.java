package fr.unify.identity.infrastructure.persistence;

import fr.unify.identity.application.DesignSystemFontRepository;
import fr.unify.identity.application.FontKeyAlreadyExistsException;
import fr.unify.identity.application.FontLabelAlreadyExistsException;
import fr.unify.identity.domain.DesignSystemFont;
import fr.unify.identity.domain.DesignSystemFontFile;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

/**
 * Adaptateur JDBC du catalogue des polices importées du design system (table {@code
 * design_system_fonts}, migration V19). Le contenu binaire est stocké en {@code bytea}.
 */
@Repository
public class JdbcDesignSystemFontRepositoryAdapter implements DesignSystemFontRepository {

  private static final String SELECT_COLUMNS =
      "select key, label, category, sha256, byte_size from design_system_fonts";
  private static final RowMapper<DesignSystemFont> ROW_MAPPER =
      (resultSet, rowNumber) ->
          new DesignSystemFont(
              resultSet.getString("key"),
              resultSet.getString("label"),
              resultSet.getString("category"),
              resultSet.getString("sha256"),
              resultSet.getInt("byte_size"));
  private static final RowMapper<DesignSystemFontFile> FILE_ROW_MAPPER =
      (resultSet, rowNumber) ->
          new DesignSystemFontFile(
              ROW_MAPPER.mapRow(resultSet, rowNumber), resultSet.getBytes("file_content"));

  private final JdbcTemplate jdbcTemplate;

  public JdbcDesignSystemFontRepositoryAdapter(JdbcTemplate jdbcTemplate) {
    this.jdbcTemplate = Objects.requireNonNull(jdbcTemplate, "jdbcTemplate");
  }

  @Override
  public List<DesignSystemFont> findAll() {
    return jdbcTemplate.query(SELECT_COLUMNS + " order by lower(label), key", ROW_MAPPER);
  }

  @Override
  public Optional<DesignSystemFont> findByKey(String key) {
    Objects.requireNonNull(key, "key");
    return jdbcTemplate.query(SELECT_COLUMNS + " where key = ?", ROW_MAPPER, key).stream()
        .findFirst();
  }

  @Override
  public Optional<DesignSystemFontFile> findFileByKey(String key) {
    Objects.requireNonNull(key, "key");
    return jdbcTemplate
        .query(
            "select key, label, category, sha256, byte_size, file_content"
                + " from design_system_fonts where key = ?",
            FILE_ROW_MAPPER,
            key)
        .stream()
        .findFirst();
  }

  @Override
  public boolean existsByKey(String key) {
    Objects.requireNonNull(key, "key");
    Boolean exists =
        jdbcTemplate.queryForObject(
            "select exists(select 1 from design_system_fonts where key = ?)", Boolean.class, key);
    return Boolean.TRUE.equals(exists);
  }

  @Override
  public boolean existsByLabelIgnoreCase(String label) {
    Objects.requireNonNull(label, "label");
    Boolean exists =
        jdbcTemplate.queryForObject(
            "select exists(select 1 from design_system_fonts where lower(label) = lower(?))",
            Boolean.class,
            label);
    return Boolean.TRUE.equals(exists);
  }

  @Override
  public void save(DesignSystemFont font, byte[] content) {
    Objects.requireNonNull(font, "font");
    Objects.requireNonNull(content, "content");
    try {
      jdbcTemplate.update(
          """
          insert into design_system_fonts
            (key, label, category, file_content, sha256, byte_size)
          values (?, ?, ?, ?, ?, ?)
          """,
          font.key(),
          font.label(),
          font.category(),
          content,
          font.sha256(),
          font.byteSize());
    } catch (DuplicateKeyException exception) {
      if (violatesLabelConstraint(exception)) {
        throw new FontLabelAlreadyExistsException(font.label());
      }
      throw new FontKeyAlreadyExistsException(font.key());
    }
  }

  @Override
  public boolean deleteByKey(String key) {
    Objects.requireNonNull(key, "key");
    return jdbcTemplate.update("delete from design_system_fonts where key = ?", key) > 0;
  }

  private static boolean violatesLabelConstraint(DuplicateKeyException exception) {
    String message = exception.getMessage();
    return message != null && message.contains("uq_design_system_fonts_label_lower");
  }
}
