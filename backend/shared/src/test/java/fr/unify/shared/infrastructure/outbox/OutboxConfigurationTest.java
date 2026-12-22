package fr.unify.shared.infrastructure.outbox;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import fr.unify.shared.application.DomainEventPublisher;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

class OutboxConfigurationTest {

  @Test
  void createsOutboxDomainEventPublisher() {
    OutboxConfiguration configuration = new OutboxConfiguration();

    DomainEventPublisher publisher =
        configuration.domainEventPublisher(mock(JdbcTemplate.class), 5);

    assertThat(publisher).isInstanceOf(JdbcOutboxAdapter.class);
  }
}
