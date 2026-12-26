package fr.unify.identity.infrastructure.persistence;

import fr.unify.identity.application.EmailChangeRequestRepository;
import fr.unify.identity.domain.EmailChangeChannel;
import fr.unify.identity.domain.EmailChangeLanguage;
import fr.unify.identity.domain.EmailChangeRequest;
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
import org.springframework.stereotype.Repository;

/**
 * Adaptateur JDBC des demandes de changement d'e-mail en attente (table {@code
 * email_change_requests}, migration V17). Il participe à la transaction du cas d'usage courant.
 */
@Repository
public class JdbcEmailChangeRequestRepositoryAdapter implements EmailChangeRequestRepository {

  private static final String COLUMNS =
      "id, person_id, new_email, language, requested_by, channel, token_hash, created_at,"
          + " expires_at";
  private static final RowMapper<EmailChangeRequest> ROW_MAPPER =
      JdbcEmailChangeRequestRepositoryAdapter::mapRow;

  private final JdbcTemplate jdbcTemplate;

  public JdbcEmailChangeRequestRepositoryAdapter(JdbcTemplate jdbcTemplate) {
    this.jdbcTemplate = Objects.requireNonNull(jdbcTemplate, "jdbcTemplate");
  }

  @Override
  public EmailChangeRequest save(EmailChangeRequest request) {
    Objects.requireNonNull(request, "request");
    jdbcTemplate.update(
        """
        insert into email_change_requests
          (id, person_id, new_email, language, requested_by, channel, token_hash, created_at,
           expires_at)
        values (?, ?, ?, ?, ?, ?, ?, ?, ?)
        """,
        request.id(),
        request.personId(),
        request.newEmail(),
        request.language().code(),
        request.requestedBy(),
        request.channel().name(),
        request.tokenHash(),
        timestamp(request.createdAt()),
        timestamp(request.expiresAt()));
    return request;
  }

  @Override
  public Optional<EmailChangeRequest> findByPersonId(UUID personId) {
    Objects.requireNonNull(personId, "personId");
    List<EmailChangeRequest> rows =
        jdbcTemplate.query(
            "select " + COLUMNS + " from email_change_requests where person_id = ?",
            ROW_MAPPER,
            personId);
    return rows.stream().findFirst();
  }

  @Override
  public Optional<EmailChangeRequest> findByNewEmail(String newEmail) {
    Objects.requireNonNull(newEmail, "newEmail");
    List<EmailChangeRequest> rows =
        jdbcTemplate.query(
            "select " + COLUMNS + " from email_change_requests where new_email = ?",
            ROW_MAPPER,
            newEmail);
    return rows.stream().findFirst();
  }

  @Override
  public Optional<EmailChangeRequest> findByTokenHashForUpdate(String tokenHash) {
    Objects.requireNonNull(tokenHash, "tokenHash");
    List<EmailChangeRequest> rows =
        jdbcTemplate.query(
            "select " + COLUMNS + " from email_change_requests where token_hash = ? for update",
            ROW_MAPPER,
            tokenHash);
    return rows.stream().findFirst();
  }

  @Override
  public void deleteByPersonId(UUID personId) {
    Objects.requireNonNull(personId, "personId");
    jdbcTemplate.update("delete from email_change_requests where person_id = ?", personId);
  }

  @Override
  public int deleteExpired(Instant now) {
    Objects.requireNonNull(now, "now");
    return jdbcTemplate.update(
        "delete from email_change_requests where expires_at <= ?", timestamp(now));
  }

  private static OffsetDateTime timestamp(Instant instant) {
    return OffsetDateTime.ofInstant(instant, ZoneOffset.UTC);
  }

  private static EmailChangeRequest mapRow(ResultSet resultSet, int rowNumber) throws SQLException {
    String languageCode = resultSet.getString("language");
    return EmailChangeRequest.reconstitute(
        resultSet.getObject("id", UUID.class),
        resultSet.getObject("person_id", UUID.class),
        resultSet.getString("new_email"),
        EmailChangeLanguage.fromCode(languageCode)
            .orElseThrow(
                () -> new IllegalStateException("Langue inconnue en base : " + languageCode)),
        resultSet.getString("requested_by"),
        EmailChangeChannel.valueOf(resultSet.getString("channel")),
        resultSet.getString("token_hash"),
        resultSet.getObject("created_at", OffsetDateTime.class).toInstant(),
        resultSet.getObject("expires_at", OffsetDateTime.class).toInstant());
  }
}
