package fr.unify.shared.infrastructure.security;

import fr.unify.shared.application.SessionRevocationPort;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * Stockage PostgreSQL des révocations de sessions par sujet : conserve l'instant de la dernière
 * révocation afin de rejeter les jetons émis avant celui-ci.
 */
public class JdbcSessionRevocationStore implements SessionRevocationPort {

  private final JdbcTemplate jdbcTemplate;

  public JdbcSessionRevocationStore(JdbcTemplate jdbcTemplate) {
    this.jdbcTemplate = Objects.requireNonNull(jdbcTemplate, "jdbcTemplate");
  }

  @Override
  public void revoke(String subject) {
    Objects.requireNonNull(subject, "subject");
    jdbcTemplate.update(
        """
        insert into session_revocations (subject, revoked_at)
        values (?, now())
        on conflict (subject) do update set revoked_at = excluded.revoked_at
        """,
        subject);
  }

  @Override
  public Optional<Instant> revokedAt(String subject) {
    Objects.requireNonNull(subject, "subject");
    List<Timestamp> timestamps =
        jdbcTemplate.query(
            "select revoked_at from session_revocations where subject = ?",
            (resultSet, rowNumber) -> resultSet.getTimestamp("revoked_at"),
            subject);
    return timestamps.stream().findFirst().map(Timestamp::toInstant);
  }
}
