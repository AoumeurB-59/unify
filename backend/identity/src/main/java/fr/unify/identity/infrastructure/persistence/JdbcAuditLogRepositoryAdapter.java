package fr.unify.identity.infrastructure.persistence;

import fr.unify.identity.application.AuditLogQuery;
import fr.unify.identity.application.AuditLogRepository;
import fr.unify.identity.application.AuditPageResult;
import fr.unify.identity.application.AuditPersonSearch;
import fr.unify.identity.domain.AuditEntry;
import fr.unify.identity.domain.AuditEventType;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

/**
 * Adaptateur JDBC du journal d'audit append-only. Le rôle applicatif ne dispose que de SELECT et
 * INSERT sur {@code audit_logs} (migration V5) ; l'ajout sérialise les concurrents par un verrou
 * consultatif transactionnel PostgreSQL pour ne jamais bifurquer la chaîne de hachage.
 */
@Repository
public class JdbcAuditLogRepositoryAdapter implements AuditLogRepository {

  private static final long ADVISORY_LOCK_KEY = 0x41554449544C4F47L;
  private static final String COLUMNS =
      "id, sequence, occurred_at, actor, event_type, person_pseudonym, correlation_id, details,"
          + " previous_hash, entry_hash";
  private static final JsonMapper JSON = JsonMapper.builder().build();
  private static final TypeReference<Map<String, String>> STRING_MAP = new TypeReference<>() {};
  private static final RowMapper<AuditEntry> ROW_MAPPER = JdbcAuditLogRepositoryAdapter::mapRow;

  private final JdbcTemplate jdbcTemplate;

  public JdbcAuditLogRepositoryAdapter(JdbcTemplate jdbcTemplate) {
    this.jdbcTemplate = Objects.requireNonNull(jdbcTemplate, "jdbcTemplate");
  }

  @Override
  public void lockForAppend() {
    jdbcTemplate.execute(
        (ConnectionCallback<Void>)
            connection -> {
              try (PreparedStatement statement =
                  connection.prepareStatement("select pg_advisory_xact_lock(?)")) {
                statement.setLong(1, ADVISORY_LOCK_KEY);
                statement.execute();
              }
              return null;
            });
  }

  @Override
  public Optional<AuditEntry> findLast() {
    List<AuditEntry> entries =
        jdbcTemplate.query(
            "select " + COLUMNS + " from audit_logs order by sequence desc limit 1", ROW_MAPPER);
    return entries.stream().findFirst();
  }

  @Override
  public AuditEntry append(AuditEntry entry) {
    String sql =
        """
        insert into audit_logs
          (id, occurred_at, actor, event_type, person_pseudonym, correlation_id, details,
           previous_hash, entry_hash)
        values (?, ?, ?, ?, ?, ?, ?::jsonb, ?, ?)
        returning sequence
        """;
    Long sequence =
        jdbcTemplate.queryForObject(
            sql,
            (resultSet, rowNumber) -> resultSet.getLong(1),
            entry.id(),
            OffsetDateTime.ofInstant(entry.occurredAt(), ZoneOffset.UTC),
            entry.actor(),
            entry.eventType().name(),
            entry.personPseudonym(),
            entry.correlationId(),
            toJson(entry.details()),
            entry.previousHash(),
            entry.hash());
    return entry.withSequence(sequence == null ? 0L : sequence);
  }

  @Override
  public AuditPageResult search(AuditLogQuery query) {
    StringBuilder where = new StringBuilder(" where 1 = 1");
    List<Object> parameters = new ArrayList<>();
    if (query.from() != null) {
      where.append(" and occurred_at >= ?");
      parameters.add(OffsetDateTime.ofInstant(query.from(), ZoneOffset.UTC));
    }
    if (query.to() != null) {
      where.append(" and occurred_at < ?");
      parameters.add(OffsetDateTime.ofInstant(query.to(), ZoneOffset.UTC));
    }
    if (query.eventType() != null) {
      where.append(" and event_type = ?");
      parameters.add(query.eventType().name());
    }
    if (query.personPseudonym() != null) {
      where.append(" and person_pseudonym = ?");
      parameters.add(query.personPseudonym());
    }
    if (query.personSearch() != null) {
      appendPersonSearch(where, parameters, query.personSearch());
    }
    Long total =
        jdbcTemplate.queryForObject(
            "select count(*) from audit_logs" + where, Long.class, parameters.toArray());
    long totalElements = total == null ? 0L : total;

    List<Object> pageParameters = new ArrayList<>(parameters);
    pageParameters.add(query.size());
    pageParameters.add((long) query.page() * query.size());
    List<AuditEntry> items =
        jdbcTemplate.query(
            "select "
                + COLUMNS
                + " from audit_logs"
                + where
                + " order by sequence desc limit ? offset ?",
            ROW_MAPPER,
            pageParameters.toArray());
    int totalPages =
        query.size() == 0 ? 0 : (int) ((totalElements + query.size() - 1) / query.size());
    return new AuditPageResult(items, query.page(), query.size(), totalElements, totalPages);
  }

  private static void appendPersonSearch(
      StringBuilder where, List<Object> parameters, AuditPersonSearch search) {
    List<String> clauses = new ArrayList<>();
    if (!search.actorSubjects().isEmpty()) {
      clauses.add("actor in (" + placeholders(search.actorSubjects().size()) + ")");
    }
    if (!search.personPseudonyms().isEmpty()) {
      clauses.add("person_pseudonym in (" + placeholders(search.personPseudonyms().size()) + ")");
    }
    if (clauses.isEmpty()) {
      where.append(" and 1 = 0");
      return;
    }
    where.append(" and (").append(String.join(" or ", clauses)).append(")");
    parameters.addAll(search.actorSubjects());
    parameters.addAll(search.personPseudonyms());
  }

  private static String placeholders(int count) {
    return String.join(", ", Collections.nCopies(count, "?"));
  }

  @Override
  public AuditPageResult searchAuthenticationEvents(String personPseudonym, int page, int size) {
    List<String> authenticationTypes =
        Arrays.stream(AuditEventType.values())
            .filter(AuditEventType::isAuthenticationEvent)
            .map(Enum::name)
            .toList();
    String placeholders = String.join(", ", Collections.nCopies(authenticationTypes.size(), "?"));
    String where = " where person_pseudonym = ? and event_type in (" + placeholders + ")";
    List<Object> parameters = new ArrayList<>();
    parameters.add(personPseudonym);
    parameters.addAll(authenticationTypes);
    Long total =
        jdbcTemplate.queryForObject(
            "select count(*) from audit_logs" + where, Long.class, parameters.toArray());
    long totalElements = total == null ? 0L : total;
    List<Object> pageParameters = new ArrayList<>(parameters);
    pageParameters.add(size);
    pageParameters.add((long) page * size);
    List<AuditEntry> items =
        jdbcTemplate.query(
            "select "
                + COLUMNS
                + " from audit_logs"
                + where
                + " order by sequence desc limit ? offset ?",
            ROW_MAPPER,
            pageParameters.toArray());
    int totalPages = size == 0 ? 0 : (int) ((totalElements + size - 1) / size);
    return new AuditPageResult(items, page, size, totalElements, totalPages);
  }

  @Override
  public List<AuditEntry> findAllOrderedBySequence() {
    return jdbcTemplate.query(
        "select " + COLUMNS + " from audit_logs order by sequence asc", ROW_MAPPER);
  }

  private static AuditEntry mapRow(ResultSet resultSet, int rowNumber) throws SQLException {
    return AuditEntry.reconstitute(
        resultSet.getObject("id", UUID.class),
        resultSet.getLong("sequence"),
        resultSet.getObject("occurred_at", OffsetDateTime.class).toInstant(),
        resultSet.getString("actor"),
        AuditEventType.valueOf(resultSet.getString("event_type")),
        resultSet.getString("person_pseudonym"),
        resultSet.getString("correlation_id"),
        fromJson(resultSet.getString("details")),
        resultSet.getString("previous_hash"),
        resultSet.getString("entry_hash"));
  }

  private static String toJson(Map<String, String> details) {
    return JSON.writeValueAsString(details);
  }

  private static Map<String, String> fromJson(String raw) {
    if (raw == null || raw.isBlank()) {
      return Map.of();
    }
    Map<String, String> parsed = JSON.readValue(raw, STRING_MAP);
    return parsed == null ? Map.of() : parsed;
  }
}
