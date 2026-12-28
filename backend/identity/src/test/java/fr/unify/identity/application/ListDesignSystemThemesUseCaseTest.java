package fr.unify.identity.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import fr.unify.identity.domain.DesignSystemTheme;
import fr.unify.identity.domain.IdentityPermissions;
import fr.unify.shared.application.AccessDeniedException;
import fr.unify.shared.domain.Permission;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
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
          repository(() -> {
            repositoryRead = true;
            return STORED;
          }),
          permission -> {
            requiredPermissions.add(permission);
            if (!authorized) {
              throw new AccessDeniedException("refus");
            }
          });

  private static DesignSystemThemeRepository repository(
      java.util.function.Supplier<List<DesignSystemTheme>> findAll) {
    return new DesignSystemThemeRepository() {
      @Override
      public List<DesignSystemTheme> findAll() {
        return findAll.get();
      }

      @Override
      public Optional<DesignSystemTheme> findByKey(String key) {
        return findAll.get().stream().filter(theme -> theme.key().equals(key)).findFirst();
      }

      @Override
      public Optional<DesignSystemTheme> findDefault() {
        return findAll.get().stream().filter(DesignSystemTheme::isDefault).findFirst();
      }

      @Override
      public boolean existsByLabelIgnoreCase(String label) {
        return false;
      }

      @Override
      public boolean referencesFontKey(String fontKey) {
        return false;
      }

      @Override
      public void save(DesignSystemTheme theme) {
        throw new AssertionError("la consultation ne doit pas enregistrer de thème");
      }

      @Override
      public void setDefault(String key) {
        throw new AssertionError("la consultation ne doit pas désigner de thème par défaut");
      }

      @Override
      public boolean deleteByKey(String key) {
        throw new AssertionError("la consultation ne doit pas supprimer de thème");
      }
    };
  }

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
            repository(() -> List.of(new DesignSystemTheme("ocean", "Océan", true, false, "{}"))),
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
