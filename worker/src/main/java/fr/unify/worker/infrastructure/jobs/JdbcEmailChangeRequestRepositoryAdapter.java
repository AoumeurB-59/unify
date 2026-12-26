package fr.unify.worker.infrastructure.jobs;

import fr.unify.worker.application.EmailChangeRequestRepository;
import fr.unify.worker.domain.EmailChangeLanguage;
import fr.unify.worker.domain.EmailChangeRequest;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

/** Adaptateur JDBC des demandes de changement d'e-mail lu et mis à jour par le worker. */
public class JdbcEmailChangeRequestRepositoryAdapter implements EmailChangeRequestRepository {

  private static final RowMapper<EmailChangeRequest> ROW_MAPPER =
      JdbcEmailChangeRequestRepositoryAdapter::mapRow;

  private final JdbcTemplate jdbcTemplate;

  public JdbcEmailChangeRequestRepositoryAdapter(JdbcTemplate jdbcTemplate) {
    this.jdbcTemplate = Objects.requireNonNull(jdbcTemplate, "jdbcTemplate");
  }

  @Override
  public Optional<EmailChangeRequest> findById(UUID id) {
    Objects.requireNonNull(id, "id");
    List<EmailChangeRequest> rows =
        jdbcTemplate.query(
            """
            select id, person_id, new_email, language, expires_at, token_hash
            from email_change_requests
            where id = ?
            """,
            ROW_MAPPER,
            id);
    return rows.stream().findFirst();
  }

  @Override
  public Optional<String> findPersonEmail(UUID personId) {
    Objects.requireNonNull(personId, "personId");
    List<String> emails =
        jdbcTemplate.query(
            "select email from persons where id = ?",
            (resultSet, rowNumber) -> resultSet.getString("email"),
            personId);
    return emails.stream().findFirst();
  }

  @Override
  public boolean recordTokenHash(UUID id, String tokenHash, Instant now) {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(tokenHash, "tokenHash");
    Objects.requireNonNull(now, "now");
    return jdbcTemplate.update(
            """
            update email_change_requests
            set token_hash = ?
            where id = ? and expires_at > ?
            """,
            tokenHash,
            id,
            OffsetDateTime.ofInstant(now, ZoneOffset.UTC))
        == 1;
  }

  @Override
  public int deleteExpired(Instant now) {
    Objects.requireNonNull(now, "now");
    return jdbcTemplate.update(
        "delete from email_change_requests where expires_at <= ?",
        OffsetDateTime.ofInstant(now, ZoneOffset.UTC));
  }

  private static EmailChangeRequest mapRow(ResultSet resultSet, int rowNumber) throws SQLException {
    return new EmailChangeRequest(
        resultSet.getObject("id", UUID.class),
        resultSet.getObject("person_id", UUID.class),
        resultSet.getString("new_email"),
        EmailChangeLanguage.fromCode(resultSet.getString("language")),
        resultSet.getObject("expires_at", OffsetDateTime.class).toInstant(),
        resultSet.getString("token_hash"));
  }
}
