package fr.unify.identity.infrastructure.persistence;

import fr.unify.identity.application.ProfileRepository;
import fr.unify.identity.domain.Profile;
import fr.unify.identity.domain.ProfileColor;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

/** Adaptateur JDBC du catalogue des Profils stockés en base (ADR 0043). */
@Repository
public class JdbcProfileRepositoryAdapter implements ProfileRepository {

  private static final String COLUMNS =
      "code, name_fr, name_ar, name_en, description_fr, description_ar, description_en, color,"
          + " mfa_required, created_at";
  private static final RowMapper<Profile> ROW_MAPPER = JdbcProfileRepositoryAdapter::mapRow;

  private final JdbcTemplate jdbcTemplate;

  public JdbcProfileRepositoryAdapter(JdbcTemplate jdbcTemplate) {
    this.jdbcTemplate = Objects.requireNonNull(jdbcTemplate, "jdbcTemplate");
  }

  @Override
  public List<Profile> findAll() {
    return jdbcTemplate.query(
        "select " + COLUMNS + " from profiles order by created_at, code", ROW_MAPPER);
  }

  @Override
  public Optional<Profile> findByCode(String code) {
    if (code == null || code.isBlank()) {
      return Optional.empty();
    }
    List<Profile> rows =
        jdbcTemplate.query("select " + COLUMNS + " from profiles where code = ?", ROW_MAPPER, code);
    return rows.stream().findFirst();
  }

  @Override
  public Map<String, Profile> findByCodes(Collection<String> codes) {
    Objects.requireNonNull(codes, "codes");
    if (codes.isEmpty()) {
      return Map.of();
    }
    String placeholders = String.join(", ", Collections.nCopies(codes.size(), "?"));
    List<Profile> rows =
        jdbcTemplate.query(
            "select " + COLUMNS + " from profiles where code in (" + placeholders + ")",
            ROW_MAPPER,
            codes.toArray());
    Map<String, Profile> byCode = new LinkedHashMap<>();
    for (Profile profile : rows) {
      byCode.put(profile.code(), profile);
    }
    return byCode;
  }

  @Override
  public void create(Profile profile) {
    Objects.requireNonNull(profile, "profile");
    jdbcTemplate.update(
        """
        insert into profiles (
          code, name_fr, name_ar, name_en, description_fr, description_ar, description_en,
          color, mfa_required, created_at
        ) values (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
        """,
        profile.code(),
        profile.nameFr(),
        profile.nameAr(),
        profile.nameEn(),
        profile.descriptionFr(),
        profile.descriptionAr(),
        profile.descriptionEn(),
        profile.color().value(),
        profile.mfaRequired(),
        OffsetDateTime.ofInstant(profile.createdAt(), ZoneOffset.UTC));
  }

  @Override
  public boolean update(Profile profile) {
    Objects.requireNonNull(profile, "profile");
    int updated =
        jdbcTemplate.update(
            """
            update profiles
            set name_fr = ?, name_ar = ?, name_en = ?,
                description_fr = ?, description_ar = ?, description_en = ?,
                color = ?, mfa_required = ?
            where code = ?
            """,
            profile.nameFr(),
            profile.nameAr(),
            profile.nameEn(),
            profile.descriptionFr(),
            profile.descriptionAr(),
            profile.descriptionEn(),
            profile.color().value(),
            profile.mfaRequired(),
            profile.code());
    return updated > 0;
  }

  @Override
  public boolean deleteByCode(String code) {
    if (code == null || code.isBlank()) {
      return false;
    }
    return jdbcTemplate.update("delete from profiles where code = ?", code) > 0;
  }

  @Override
  public boolean existsCodeOrHistory(String code) {
    if (code == null || code.isBlank()) {
      return false;
    }
    Boolean exists =
        jdbcTemplate.queryForObject(
            """
            select exists(select 1 from profiles where code = ?)
                or exists(select 1 from permission_matrix_changes where profile = ?)
                or exists(
                  select 1 from audit_logs
                  where event_type in ('PROFILE_CREATED', 'PROFILE_UPDATED', 'PROFILE_DELETED')
                    and details ->> 'profile' = ?)
            """,
            Boolean.class,
            code,
            code,
            code);
    return Boolean.TRUE.equals(exists);
  }

  private static Profile mapRow(ResultSet resultSet, int rowNumber) throws SQLException {
    return new Profile(
        resultSet.getString("code"),
        resultSet.getString("name_fr"),
        resultSet.getString("name_ar"),
        resultSet.getString("name_en"),
        resultSet.getString("description_fr"),
        resultSet.getString("description_ar"),
        resultSet.getString("description_en"),
        ProfileColor.fromValue(resultSet.getString("color")),
        resultSet.getBoolean("mfa_required"),
        resultSet.getObject("created_at", OffsetDateTime.class).toInstant());
  }
}
