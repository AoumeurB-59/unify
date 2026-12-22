package fr.unify.shared.infrastructure.outbox;

import fr.unify.shared.application.DomainEvent;
import fr.unify.shared.application.DomainEventPublisher;
import java.util.Objects;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import tools.jackson.databind.json.JsonMapper;

/**
 * Adaptateur outbox : écrit l'événement de domaine dans la table PostgreSQL {@code jobs} en
 * participant à la transaction active du cas d'usage (ADR 0019, ADR 0036). Un doublon de couple
 * (type, clé d'idempotence) est ignoré.
 */
public class JdbcOutboxAdapter implements DomainEventPublisher {

  private static final String INSERT_SQL =
      """
      insert into jobs (type, idempotency_key, payload, max_attempts)
      values (?, ?, ?::jsonb, ?)
      on conflict (type, idempotency_key) do nothing
      """;

  private static final JsonMapper JSON = JsonMapper.builder().build();

  private final JdbcTemplate jdbcTemplate;
  private final int maxAttempts;

  public JdbcOutboxAdapter(JdbcTemplate jdbcTemplate, int maxAttempts) {
    this.jdbcTemplate = Objects.requireNonNull(jdbcTemplate, "jdbcTemplate");
    if (maxAttempts <= 0) {
      throw new IllegalArgumentException("maxAttempts doit être strictement positif");
    }
    this.maxAttempts = maxAttempts;
  }

  @Override
  public void publish(DomainEvent event) {
    Objects.requireNonNull(event, "event");
    if (!TransactionSynchronizationManager.isActualTransactionActive()) {
      throw new IllegalStateException(
          "La publication d'un événement de domaine exige une transaction active");
    }
    jdbcTemplate.update(
        INSERT_SQL,
        event.type(),
        event.idempotencyKey(),
        JSON.writeValueAsString(event.payload()),
        maxAttempts);
  }
}
