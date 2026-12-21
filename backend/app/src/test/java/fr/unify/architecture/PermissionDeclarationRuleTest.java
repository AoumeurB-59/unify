package fr.unify.architecture;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import fr.unify.identity.domain.IdentityPermissions;
import fr.unify.person.CatalogMethodLeakFixture;
import fr.unify.person.PermissionLeakFixture;
import fr.unify.person.UndeclaredPermissionFixture;
import fr.unify.person.domain.PersonPermissions;
import org.junit.jupiter.api.Test;

class PermissionDeclarationRuleTest {

  @Test
  void detectsPermissionConstUsedFromAnotherContext() {
    JavaClasses classes =
        new ClassFileImporter()
            .importClasses(
                PermissionLeakFixture.class, PersonPermissions.class, IdentityPermissions.class);

    assertRuleViolation(classes, "PermissionLeakFixture", "IdentityPermissions");
  }

  @Test
  void detectsCatalogMethodCalledFromAnotherContext() {
    JavaClasses classes =
        new ClassFileImporter()
            .importClasses(
                CatalogMethodLeakFixture.class, PersonPermissions.class, IdentityPermissions.class);

    assertRuleViolation(classes, "CatalogMethodLeakFixture", "IdentityPermissions");
  }

  @Test
  void detectsPermissionConstructedOutsideCatalog() {
    JavaClasses classes = new ClassFileImporter().importClasses(UndeclaredPermissionFixture.class);

    assertRuleViolation(classes, "UndeclaredPermissionFixture", "catalogue");
  }

  private static void assertRuleViolation(
      JavaClasses classes, String expectedClass, String expectedDetail) {
    assertThatThrownBy(() ->
            HexagonalArchitectureTest
                .business_modules_only_use_permissions_declared_by_their_context
                .check(classes))
        .isInstanceOf(AssertionError.class)
        .hasMessageContaining(expectedClass)
        .hasMessageContaining(expectedDetail);
  }
}
