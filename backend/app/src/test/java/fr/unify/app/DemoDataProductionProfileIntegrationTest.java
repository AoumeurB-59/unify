package fr.unify.app;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.testcontainers.containers.PostgreSQLContainer;

@SpringBootTest(
    webEnvironment = SpringBootTest.WebEnvironment.NONE,
    properties = "unify.demo.enabled=true")
@ActiveProfiles("prod")
class DemoDataProductionProfileIntegrationTest extends SharedIntegrationTest {

  private static final OtlpCaptureServer OTLP = SharedTestInfrastructure.OTLP;

  private static final PostgreSQLContainer<?> POSTGRES = SharedTestInfrastructure.POSTGRES;

  @Autowired private JdbcTemplate jdbcTemplate;
  @Autowired private ApplicationContext context;

  @Test
  void doesNotLoadDemoDataInProductionProfileEvenWhenPropertyIsEnabled() {
    assertThat(count("persons")).isZero();
    assertThat(count("user_accounts")).isZero();
    assertThat(count("user_account_profiles")).isZero();
    assertThat(count("audit_logs")).isZero();
    assertThat(context.getBeansOfType(DemoDataRunner.class)).isEmpty();
  }

  private int count(String table) {
    Integer count = jdbcTemplate.queryForObject("select count(*) from " + table, Integer.class);
    return count == null ? 0 : count;
  }
}
