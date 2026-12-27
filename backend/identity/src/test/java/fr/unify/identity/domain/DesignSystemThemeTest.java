package fr.unify.identity.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

class DesignSystemThemeTest {

  @Test
  void constructsAValidThemeAndTrimsTheLabel() {
    DesignSystemTheme theme =
        new DesignSystemTheme("papier-encre", "  Papier & Encre  ", true, true, "{}");

    assertThat(theme.key()).isEqualTo("papier-encre");
    assertThat(theme.label()).isEqualTo("Papier & Encre");
    assertThat(theme.builtIn()).isTrue();
    assertThat(theme.isDefault()).isTrue();
    assertThat(theme.config()).isEqualTo("{}");
  }

  @Test
  void rejectsKeysOutsideTheStableFormat() {
    assertThatThrownBy(() -> new DesignSystemTheme(null, "Libellé", false, false, "{}"))
        .isInstanceOf(NullPointerException.class);
    assertThatThrownBy(() -> new DesignSystemTheme("Papier", "Libellé", false, false, "{}"))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> new DesignSystemTheme("-papier", "Libellé", false, false, "{}"))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> new DesignSystemTheme("a".repeat(101), "Libellé", false, false, "{}"))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> new DesignSystemTheme("papier_encre", "Libellé", false, false, "{}"))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void rejectsBlankOrTooLongLabels() {
    assertThatThrownBy(() -> new DesignSystemTheme("ocean", null, false, false, "{}"))
        .isInstanceOf(NullPointerException.class);
    assertThatThrownBy(() -> new DesignSystemTheme("ocean", "   ", false, false, "{}"))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> new DesignSystemTheme("ocean", "a".repeat(101), false, false, "{}"))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void acceptsAFullLengthKeyAndLabelAndRejectsMissingConfig() {
    DesignSystemTheme theme =
        new DesignSystemTheme("a".repeat(100), "b".repeat(100), false, false, "{}");

    assertThat(theme.key()).hasSize(100);
    assertThat(theme.label()).hasSize(100);
    assertThatThrownBy(() -> new DesignSystemTheme("ocean", "Océan", false, false, null))
        .isInstanceOf(NullPointerException.class);
    assertThatThrownBy(() -> new DesignSystemTheme("ocean", "Océan", false, false, "   "))
        .isInstanceOf(IllegalArgumentException.class);
  }
}
