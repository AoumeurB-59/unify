package fr.unify.identity.infrastructure.persistence;

import fr.unify.identity.application.PermissionMatrixChangePage;
import fr.unify.identity.application.PermissionMatrixChangeRepository;
import fr.unify.identity.domain.PermissionMatrixChange;
import fr.unify.identity.domain.Profile;
import fr.unify.shared.domain.Permission;
import fr.unify.shared.domain.PermissionAction;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

/** Adaptateur JDBC de l'historique des modifications de la matrice Profil → permissions. */
@Repository
public class JdbcPermissionMatrixChangeRepositoryAdapter
    implements PermissionMatrixChangeRepository {

  private static final String COLUMNS =
      "id, sequence, occurred_at, actor, person_pseudonym, profile, module, feature, action,"
          + " granted_before, granted_after";
  private static final RowMapper<PermissionMatrixChange> ROW_MAPPER =
      JdbcPermissionMatrixChangeRepositoryAdapter::mapRow;

  private final JdbcTemplate jdbcTemplate;

  public JdbcPermissionMatrixChangeRepositoryAdapter(JdbcTemplate jdbcTemplate) {
    this.jdbcTemplate = Objects.requireNonNull(jdbcTemplate, "jdbcTemplate");
  }

  @Override
  public PermissionMatrixChange append(PermissionMatrixChange change) {
    Objects.requireNonNull(change, "change");
    String sql =
        """
        insert into permission_matrix_changes
          (id, occurred_at, actor, person_pseudonym, profile, module, feature, action,
           granted_before, granted_after)
        values (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
        returning sequence
        """;
    Long sequence =
        jdbcTemplate.queryForObject(
            sql,
            (resultSet, rowNumber) -> resultSet.getLong(1),
            change.id(),
            OffsetDateTime.ofInstant(change.occurredAt(), ZoneOffset.UTC),
            change.actor(),
            change.personPseudonym(),
            change.profile().name(),
            change.permission().module(),
            change.permission().feature(),
            change.permission().action().name(),
            change.grantedBefore(),
            change.grantedAfter());
    return change.withSequence(sequence == null ? 0L : sequence);
  }

  @Override
  public PermissionMatrixChangePage search(int page, int size) {
    Long total =
        jdbcTemplate.queryForObject("select count(*) from permission_matrix_changes", Long.class);
    long totalElements = total == null ? 0L : total;
    List<PermissionMatrixChange> items =
        jdbcTemplate.query(
            "select "
                + COLUMNS
                + " from permission_matrix_changes order by sequence desc limit ? offset ?",
            ROW_MAPPER,
            size,
            (long) page * size);
    int totalPages = size == 0 ? 0 : (int) ((totalElements + size - 1) / size);
    return new PermissionMatrixChangePage(items, page, size, totalElements, totalPages);
  }

  @Override
  public List<PermissionMatrixChange> findAllOrderedBySequence() {
    return jdbcTemplate.query(
        "select " + COLUMNS + " from permission_matrix_changes order by sequence asc", ROW_MAPPER);
  }

  private static PermissionMatrixChange mapRow(ResultSet resultSet, int rowNumber)
      throws SQLException {
    Permission permission =
        new Permission(
            resultSet.getString("module"),
            resultSet.getString("feature"),
            PermissionAction.valueOf(resultSet.getString("action")));
    return PermissionMatrixChange.reconstitute(
        resultSet.getObject("id", UUID.class),
        resultSet.getLong("sequence"),
        resultSet.getObject("occurred_at", OffsetDateTime.class).toInstant(),
        resultSet.getString("actor"),
        resultSet.getString("person_pseudonym"),
        Profile.valueOf(resultSet.getString("profile")),
        permission,
        resultSet.getBoolean("granted_before"),
        resultSet.getBoolean("granted_after"));
  }
}
