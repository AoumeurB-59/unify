package fr.unify.app;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class UnifyApplicationTest {

  @Test
  void detectsBootstrapModeFromCommandLineFlag() {
    assertThat(
            UnifyApplication.isBootstrapMode(
                new String[] {"--unify.bootstrap.enabled=true"}, null, null))
        .isTrue();
    assertThat(
            UnifyApplication.isBootstrapMode(
                new String[] {"--unify.bootstrap.enabled"}, null, null))
        .isTrue();
    assertThat(
            UnifyApplication.isBootstrapMode(
                new String[] {"--unify.bootstrap.enabled=false"}, "true", "true"))
        .isFalse();
  }

  @Test
  void detectsBootstrapModeFromEnvironmentOrSystemProperty() {
    assertThat(UnifyApplication.isBootstrapMode(new String[] {}, "true", null)).isTrue();
    assertThat(UnifyApplication.isBootstrapMode(new String[] {}, null, "true")).isTrue();
    assertThat(UnifyApplication.isBootstrapMode(new String[] {}, "false", "false")).isFalse();
    assertThat(UnifyApplication.isBootstrapMode(null, null, null)).isFalse();
  }
}
