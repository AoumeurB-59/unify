package fr.unify.app;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import fr.unify.identity.application.BootstrapAdministratorCommand;
import fr.unify.identity.application.BootstrapFirstAdministratorUseCase;
import java.time.LocalDate;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
@Testcontainers
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class BootstrapAdministratorFailureIntegrationTest {

  private static final BootstrapKeycloakStub KEYCLOAK = new BootstrapKeycloakStub();
  private static final OtlpCaptureServer OTLP = new OtlpCaptureServer();

  @Container @ServiceConnection
  static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:17-alpine");

  @DynamicPropertySource
  static void properties(DynamicPropertyRegistry registry) {
    registry.add("management.opentelemetry.otlp.endpoint", OTLP::endpoint);
    registry.add("management.opentelemetry.tracing.export.schedule-delay", () -> "200ms");
    registry.add("management.opentelemetry.logging.export.schedule-delay", () -> "200ms");
    registry.add("management.otlp.metrics.export.step", () -> "1s");
    registry.add("unify.identity.keycloak.admin-url", KEYCLOAK::baseUrl);
    registry.add("unify.identity.keycloak.client-secret", () -> "backend-secret");
  }

  @AfterAll
  static void closeServers() {
    KEYCLOAK.close();
    OTLP.close();
  }

  @Autowired private JdbcTemplate jdbcTemplate;

  @Autowired private BootstrapFirstAdministratorUseCase useCase;

  @Test
  void rollsBackPersonAndLeavesNoAccountWhenActivationEmailFails() {
    KEYCLOAK.failActivation(true);

    assertThatThrownBy(() -> useCase.bootstrap(command()))
        .isInstanceOf(RuntimeException.class)
        .hasMessageContaining("500");
    assertThat(count("persons")).isZero();
    assertThat(count("user_accounts")).isZero();
    assertThat(count("user_account_profiles")).isZero();
    assertThat(KEYCLOAK.createUserCount()).isEqualTo(1);
    assertThat(KEYCLOAK.activationRequestCount()).isEqualTo(1);
  }

  private int count(String table) {
    Integer count = jdbcTemplate.queryForObject("select count(*) from " + table, Integer.class);
    return count == null ? 0 : count;
  }

  private static BootstrapAdministratorCommand command() {
    return new BootstrapAdministratorCommand(
        "Admin",
        "Premier",
        LocalDate.of(1980, 1, 1),
        "admin.premier@example.test",
        "+33 6 00 00 00 00");
  }
}
