package fr.unify.identity.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import fr.unify.identity.domain.DesignSystemTheme;
import fr.unify.identity.domain.IdentityPermissions;
import fr.unify.shared.application.AccessDeniedException;
import fr.unify.shared.domain.Permission;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class ListDesignSystemThemesUseCaseTest {

  private static final List<DesignSystemTheme> STORED =
      List.of(
          new DesignSystemTheme("zzz-importe", "zèbre importé", false, false, "{}"),
          new DesignSystemTheme("papier-encre", "Papier & Encre", true, true, "{}"),
          new DesignSystemTheme("ocean", "Océan", true, false, "{}"),
          new DesignSystemTheme("aaa-importe", "aaa importé", false, false, "{}"),
          new DesignSystemTheme("amethyste", "Améthyste", true, false, "{}"));

  private final List<Permission> requiredPermissions = new ArrayList<>();
  private boolean authorized = true;
  private boolean repositoryRead;

  private final ListDesignSystemThemesUseCase useCase =
      new ListDesignSystemThemesUseCase(
          () -> {
            repositoryRead = true;
            return STORED;
          },
          permission -> {
            requiredPermissions.add(permission);
            if (!authorized) {
              throw new AccessDeniedException("refus");
            }
          });

  @Test
  void publicCatalogNeedsNoPermissionAndSortsBuiltInThenImportedByLabel() {
    DesignSystemThemeCatalogView view = useCase.publicCatalog();

    assertThat(repositoryRead).isTrue();
    assertThat(requiredPermissions).isEmpty();
    assertThat(view.defaultThemeKey()).isEqualTo("papier-encre");
    assertThat(view.themes())
        .extracting(DesignSystemTheme::key)
        .containsExactly("amethyste", "ocean", "papier-encre", "aaa-importe", "zzz-importe");
  }

  @Test
  void publicCatalogReturnsNullDefaultKeyWhenNoThemeIsDefault() {
    ListDesignSystemThemesUseCase withoutDefault =
        new ListDesignSystemThemesUseCase(
            () -> List.of(new DesignSystemTheme("ocean", "Océan", true, false, "{}")),
            permission -> {
              throw new AssertionError("aucune autorisation attendue");
            });

    DesignSystemThemeCatalogView view = withoutDefault.publicCatalog();

    assertThat(view.defaultThemeKey()).isNull();
    assertThat(view.themes()).hasSize(1);
  }

  @Test
  void administrationListRequiresDesignSystemReadPermission() {
    List<DesignSystemTheme> themes = useCase.listForAdministration();

    assertThat(requiredPermissions).containsExactly(IdentityPermissions.DESIGN_SYSTEM_READ);
    assertThat(themes)
        .extracting(DesignSystemTheme::key)
        .containsExactly("amethyste", "ocean", "papier-encre", "aaa-importe", "zzz-importe");

    authorized = false;
    assertThatThrownBy(useCase::listForAdministration).isInstanceOf(AccessDeniedException.class);
    assertThat(requiredPermissions)
        .containsExactly(
            IdentityPermissions.DESIGN_SYSTEM_READ, IdentityPermissions.DESIGN_SYSTEM_READ);
  }
}
