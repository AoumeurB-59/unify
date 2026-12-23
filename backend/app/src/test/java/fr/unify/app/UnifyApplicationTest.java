package fr.unify.app;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;
import java.util.Properties;
import org.junit.jupiter.api.Test;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.WebApplicationType;
import org.springframework.mock.env.MockEnvironment;

class UnifyApplicationTest {

  @Test
  void detectsCommandModeFromBootstrapFlagWithSpringPrecedence() {
    assertThat(
            UnifyApplication.isCommandMode(
                new String[] {"--unify.bootstrap.enabled=true"}, Map.of(), new Properties()))
        .isTrue();
    assertThat(
            UnifyApplication.isCommandMode(
                new String[] {"--unify.bootstrap.enabled=false"},
                Map.of("unify.bootstrap.enabled", "true"),
                properties("unify.bootstrap.enabled", "true")))
        .isFalse();
    assertThat(
            UnifyApplication.isCommandMode(
                new String[] {"--unify.bootstrap.enabled"},
                Map.of("unify.bootstrap.enabled", "false"),
                new Properties()))
        .isTrue();
    assertThat(
            UnifyApplication.isCommandMode(
                new String[] {"--unify.bootstrap.enabled"}, Map.of(), new Properties()))
        .isTrue();
  }

  @Test
  void enablesBootstrapAtServerStartupFromEnvironmentWithoutCommandMode() {
    assertThat(
            UnifyApplication.isCommandMode(
                new String[] {}, Map.of("unify.bootstrap.enabled", "true"), new Properties()))
        .isFalse();
    assertThat(
            UnifyApplication.isCommandMode(
                new String[] {},
                Map.of("unify.bootstrap.enabled", "true"),
                properties("unify.bootstrap.enabled", "false")))
        .isFalse();
  }

  @Test
  void detectsCommandModeFromAuditVerificationFlag() {
    assertThat(
            UnifyApplication.isCommandMode(
                new String[] {"--unify.audit.verify.enabled=true"}, Map.of(), new Properties()))
        .isTrue();
    assertThat(
            UnifyApplication.isCommandMode(
                new String[] {}, Map.of("unify.audit.verify.enabled", "true"), new Properties()))
        .isTrue();
    assertThat(
            UnifyApplication.isCommandMode(
                new String[] {"--unify.audit.verify.enabled=false"},
                Map.of("unify.audit.verify.enabled", "true"),
                new Properties()))
        .isFalse();
  }

  @Test
  void detectsCommandModeFromSystemPropertyOverEnvironment() {
    Properties properties = properties("unify.bootstrap.enabled", "true");
    assertThat(
            UnifyApplication.isCommandMode(
                new String[] {}, Map.of("unify.bootstrap.enabled", "false"), properties))
        .isTrue();
    assertThat(
            UnifyApplication.isCommandMode(
                new String[] {},
                Map.of("unify.bootstrap.enabled", "true"),
                properties("unify.bootstrap.enabled", "false")))
        .isFalse();
    assertThat(
            UnifyApplication.isCommandMode(
                new String[] {}, Map.of("unify.audit.verify.enabled", " true "), new Properties()))
        .isTrue();
    assertThat(
            UnifyApplication.isCommandMode(null, Map.of("unify.bootstrap.enabled", "false"), null))
        .isFalse();
  }

  @Test
  void createsNonWebApplicationInCommandModeAndServletApplicationOtherwise() {
    SpringApplication command =
        UnifyApplication.createApplication(
            new String[] {"--unify.audit.verify.enabled=true"}, Map.of(), new Properties());
    SpringApplication regular =
        UnifyApplication.createApplication(new String[] {}, Map.of(), new Properties());
    SpringApplication bootstrapServer =
        UnifyApplication.createApplication(
            new String[] {}, Map.of("unify.bootstrap.enabled", "true"), new Properties());

    assertThat(command.getWebApplicationType()).isEqualTo(WebApplicationType.NONE);
    assertThat(regular.getWebApplicationType()).isEqualTo(WebApplicationType.SERVLET);
    assertThat(bootstrapServer.getWebApplicationType()).isEqualTo(WebApplicationType.SERVLET);
  }

  @Test
  void readsCommandModeFromResolvedEnvironmentMarkerOrAuditVerification() {
    assertThat(
            UnifyApplication.isCommandMode(
                new MockEnvironment().withProperty("unify.command-mode", "true")))
        .isTrue();
    assertThat(
            UnifyApplication.isCommandMode(
                new MockEnvironment().withProperty("unify.audit.verify.enabled", "true")))
        .isTrue();
    assertThat(
            UnifyApplication.isCommandMode(
                new MockEnvironment().withProperty("unify.bootstrap.enabled", "true")))
        .isFalse();
    assertThat(
            UnifyApplication.isCommandMode(
                new MockEnvironment().withProperty("unify.command-mode", "false")))
        .isFalse();
    assertThat(UnifyApplication.isCommandMode(new MockEnvironment())).isFalse();
  }

  private static Properties properties(String key, String value) {
    Properties properties = new Properties();
    properties.setProperty(key, value);
    return properties;
  }
}
