package fr.unify.architecture;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaConstructorCall;
import com.tngtech.archunit.core.domain.JavaField;
import com.tngtech.archunit.core.domain.JavaFieldAccess;
import com.tngtech.archunit.core.domain.JavaMethodCall;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchCondition;
import com.tngtech.archunit.lang.ArchRule;
import com.tngtech.archunit.lang.ConditionEvents;
import com.tngtech.archunit.lang.SimpleConditionEvent;
import fr.unify.shared.domain.Permission;
import java.util.Optional;

@AnalyzeClasses(packages = "fr.unify", importOptions = ImportOption.DoNotIncludeTests.class)
class HexagonalArchitectureTest {

  @ArchTest
  static final ArchRule domain_depends_only_on_java_and_domain =
      classes()
          .that()
          .resideInAPackage("..domain..")
          .should()
          .onlyDependOnClassesThat()
          .resideInAnyPackage("java..", "..domain..");

  @ArchTest
  static final ArchRule application_depends_only_on_inner_layers =
      classes()
          .that()
          .resideInAPackage("..application..")
          .should()
          .onlyDependOnClassesThat()
          .resideInAnyPackage(
              "java..", "..domain..", "..application..", "org.springframework.transaction..");

  @ArchTest
  static final ArchRule identity_business_context_is_independent_from_person =
      noClasses()
          .that()
          .resideInAPackage("fr.unify.identity..")
          .should()
          .dependOnClassesThat()
          .resideInAPackage("fr.unify.person..");

  @ArchTest
  static final ArchRule person_business_context_is_independent_from_identity =
      noClasses()
          .that()
          .resideInAPackage("fr.unify.person..")
          .should()
          .dependOnClassesThat()
          .resideInAPackage("fr.unify.identity..");

  @ArchTest
  static final ArchRule shared_socle_is_independent_from_business_contexts =
      noClasses()
          .that()
          .resideInAPackage("fr.unify.shared..")
          .should()
          .dependOnClassesThat()
          .resideInAnyPackage("fr.unify.identity..", "fr.unify.person..");

  @ArchTest
  static final ArchRule business_modules_only_use_permissions_declared_by_their_context =
      classes()
          .that()
          .resideInAnyPackage("fr.unify.identity..", "fr.unify.person..")
          .should(useOnlyPermissionsDeclaredByTheirContext());

  private static ArchCondition<JavaClass> useOnlyPermissionsDeclaredByTheirContext() {
    return new ArchCondition<>("n'utiliser que des permissions déclarées par leur contexte") {
      @Override
      public void check(JavaClass originClass, ConditionEvents events) {
        String context = contextOf(originClass.getPackageName());
        checkFieldAccesses(originClass, context, events);
        checkCatalogCalls(originClass, context, events);
        checkPermissionConstructions(originClass, context, events);
      }
    };
  }

  private static void checkFieldAccesses(
      JavaClass originClass, String context, ConditionEvents events) {
    for (JavaFieldAccess access : originClass.getFieldAccessesFromSelf()) {
      JavaClass targetOwner = access.getTargetOwner();
      Optional<JavaField> targetField = targetOwner.tryGetField(access.getName());
      if (targetField.isPresent()
          && targetField.get().getRawType().isAssignableTo(Permission.class)
          && !belongsToContext(targetOwner.getPackageName(), context)) {
        events.add(
            SimpleConditionEvent.violated(
                originClass,
                "%s utilise la permission %s.%s déclarée hors de son contexte (%s)"
                    .formatted(
                        originClass.getName(), targetOwner.getName(), access.getName(), context)));
      }
    }
  }

  private static void checkCatalogCalls(
      JavaClass originClass, String context, ConditionEvents events) {
    for (JavaMethodCall call : originClass.getMethodCallsFromSelf()) {
      JavaClass targetOwner = call.getTargetOwner();
      if (targetOwner.getSimpleName().endsWith("Permissions")
          && !belongsToContext(targetOwner.getPackageName(), context)) {
        events.add(
            SimpleConditionEvent.violated(
                originClass,
                "%s utilise le catalogue %s déclaré hors de son contexte (%s)"
                    .formatted(originClass.getName(), targetOwner.getName(), context)));
      }
    }
  }

  private static void checkPermissionConstructions(
      JavaClass originClass, String context, ConditionEvents events) {
    if (!isPermissionCatalog(originClass, context)
        && !isPersistenceReconstruction(originClass, context)) {
      for (JavaConstructorCall call : originClass.getConstructorCallsFromSelf()) {
        if (call.getTargetOwner().getName().equals(Permission.class.getName())) {
          events.add(
              SimpleConditionEvent.violated(
                  originClass,
                  "%s construit une permission hors d'un catalogue déclaré du contexte %s"
                      .formatted(originClass.getName(), context)));
        }
      }
    }
  }

  private static boolean isPermissionCatalog(JavaClass originClass, String context) {
    return originClass.getSimpleName().endsWith("Permissions")
        && belongsToContext(originClass.getPackageName(), context);
  }

  private static boolean isPersistenceReconstruction(JavaClass originClass, String context) {
    return originClass.getPackageName().startsWith(context + ".infrastructure.persistence");
  }

  private static String contextOf(String packageName) {
    String[] parts = packageName.split("\\.");
    return parts.length >= 3 ? parts[0] + "." + parts[1] + "." + parts[2] : packageName;
  }

  private static boolean belongsToContext(String packageName, String context) {
    return packageName.equals(context) || packageName.startsWith(context + ".");
  }
}
