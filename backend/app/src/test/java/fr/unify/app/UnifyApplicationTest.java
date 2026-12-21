package fr.unify.app;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.WebApplicationType;
import org.springframework.mock.env.MockEnvironment;

class UnifyApplicationTest {

  @Test
  void detectsBootstrapModeFromCommandLineFlagWithSpringPrecedence() {
    assertThat(
            UnifyApplication.isBootstrapMode(
                new String[] {"--unify.bootstrap.enabled=true"}, null, null))
        .isTrue();
    assertThat(
            UnifyApplication.isBootstrapMode(
                new String[] {"--unify.bootstrap.enabled=false"}, "true", "true"))
        .isFalse();
    assertThat(
            UnifyApplication.isBootstrapMode(
                new String[] {"--unify.bootstrap.enabled"}, "true", null))
        .isTrue();
    assertThat(
            UnifyApplication.isBootstrapMode(
                new String[] {"--unify.bootstrap.enabled"}, null, null))
        .isFalse();
  }

  @Test
  void detectsBootstrapModeFromSystemPropertyOverEnvironment() {
    assertThat(UnifyApplication.isBootstrapMode(new String[] {}, "true", null)).isTrue();
    assertThat(UnifyApplication.isBootstrapMode(new String[] {}, null, " true ")).isTrue();
    assertThat(UnifyApplication.isBootstrapMode(new String[] {}, "true", "false")).isFalse();
    assertThat(UnifyApplication.isBootstrapMode(new String[] {}, "false", "false")).isFalse();
    assertThat(UnifyApplication.isBootstrapMode(null, null, null)).isFalse();
  }

  @Test
  void createsNonWebApplicationInBootstrapModeAndServletApplicationOtherwise() {
    SpringApplication bootstrap =
        UnifyApplication.createApplication(
            new String[] {"--unify.bootstrap.enabled=true"}, null, null);
    SpringApplication regular = UnifyApplication.createApplication(new String[] {}, null, null);

    assertThat(bootstrap.getWebApplicationType()).isEqualTo(WebApplicationType.NONE);
    assertThat(regular.getWebApplicationType()).isEqualTo(WebApplicationType.SERVLET);
  }

  @Test
  void readsBootstrapEnabledFromResolvedEnvironment() {
    assertThat(
            UnifyApplication.isBootstrapEnabled(
                new MockEnvironment().withProperty("unify.bootstrap.enabled", "true")))
        .isTrue();
    assertThat(
            UnifyApplication.isBootstrapEnabled(
                new MockEnvironment().withProperty("unify.bootstrap.enabled", "false")))
        .isFalse();
    assertThat(UnifyApplication.isBootstrapEnabled(new MockEnvironment())).isFalse();
  }
}
