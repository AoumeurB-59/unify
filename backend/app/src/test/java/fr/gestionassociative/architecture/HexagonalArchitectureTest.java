package fr.gestionassociative.architecture;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

@AnalyzeClasses(
    packages = "fr.gestionassociative",
    importOptions = ImportOption.DoNotIncludeTests.class)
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
          .resideInAPackage("fr.gestionassociative.identity..")
          .should()
          .dependOnClassesThat()
          .resideInAPackage("fr.gestionassociative.person..");

  @ArchTest
  static final ArchRule person_business_context_is_independent_from_identity =
      noClasses()
          .that()
          .resideInAPackage("fr.gestionassociative.person..")
          .should()
          .dependOnClassesThat()
          .resideInAPackage("fr.gestionassociative.identity..");

  @ArchTest
  static final ArchRule shared_socle_is_independent_from_business_contexts =
      noClasses()
          .that()
          .resideInAPackage("fr.gestionassociative.shared..")
          .should()
          .dependOnClassesThat()
          .resideInAnyPackage("fr.gestionassociative.identity..", "fr.gestionassociative.person..");
}
