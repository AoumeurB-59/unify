package fr.unify.architecture;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import fr.unify.identity.domain.IdentityPermissions;
import fr.unify.person.PermissionLeakFixture;
import fr.unify.person.domain.PersonPermissions;
import org.junit.jupiter.api.Test;

class PermissionDeclarationRuleTest {

  @Test
  void detectsPermissionUsedFromAnotherContext() {
    JavaClasses classes =
        new ClassFileImporter()
            .importClasses(
                PermissionLeakFixture.class, PersonPermissions.class, IdentityPermissions.class);

    assertThatThrownBy(() ->
            HexagonalArchitectureTest
                .business_modules_only_use_permissions_declared_by_their_context
                .check(classes))
        .isInstanceOf(AssertionError.class)
        .hasMessageContaining("PermissionLeakFixture")
        .hasMessageContaining("IdentityPermissions");
  }
}
