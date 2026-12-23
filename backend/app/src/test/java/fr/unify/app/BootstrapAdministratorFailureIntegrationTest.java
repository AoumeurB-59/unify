package fr.unify.app;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import fr.unify.identity.application.BootstrapAdministratorCommand;
import fr.unify.identity.application.BootstrapFirstAdministratorUseCase;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.testcontainers.containers.PostgreSQLContainer;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
class BootstrapAdministratorFailureIntegrationTest extends SharedIntegrationTest {

  private static final KeycloakAdminStub KEYCLOAK = SharedTestInfrastructure.KEYCLOAK;
  private static final OtlpCaptureServer OTLP = SharedTestInfrastructure.OTLP;

  private static final PostgreSQLContainer<?> POSTGRES = SharedTestInfrastructure.POSTGRES;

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
