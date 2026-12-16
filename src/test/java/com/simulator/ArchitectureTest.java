package com.simulator;

import static com.tngtech.archunit.base.DescribedPredicate.not;
import static com.tngtech.archunit.core.domain.JavaClass.Predicates.resideInAPackage;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static com.tngtech.archunit.library.Architectures.layeredArchitecture;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.lang.ArchRule;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.ConfigurationProperties;

class ArchitectureTest {

  private static final JavaClasses CLASSES =
      new ClassFileImporter()
          .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
          .importPackages("com.simulator");

  @Test
  void domain_is_free_of_frameworks() {
    ArchRule rule =
        noClasses()
            .that()
            .resideInAPackage("com.simulator.domain..")
            .should()
            .dependOnClassesThat()
            .resideInAnyPackage(
                "org.springframework..",
                "jakarta.persistence..",
                "org.hibernate..",
                "com.fasterxml.jackson..",
                "tools.jackson..",
                "org.ta4j..");

    rule.check(CLASSES);
  }

  // ADR 0004: TA4j queda aislada tras el puerto del dominio.
  @Test
  void only_indicator_adapter_depends_on_ta4j() {
    ArchRule rule =
        noClasses()
            .that()
            .resideOutsideOfPackage("com.simulator.service.indicators..")
            .should()
            .dependOnClassesThat()
            .resideInAPackage("org.ta4j..");

    rule.check(CLASSES);
  }

  // ADR 0006: el HttpClient del JDK queda aislado en el adaptador de Twelve Data.
  @Test
  void only_the_twelve_data_adapter_uses_the_jdk_http_client() {
    ArchRule rule =
        noClasses()
            .that()
            .resideOutsideOfPackage("com.simulator.persistence.twelvedata..")
            .should()
            .dependOnClassesThat()
            .resideInAPackage("java.net.http..");

    rule.check(CLASSES);
  }

  // ADR 0007: JDBC, Flyway y el driver de SQLite quedan en el adaptador y en el cableado.
  @Test
  void only_the_sqlite_adapter_and_config_use_jdbc() {
    ArchRule rule =
        noClasses()
            .that()
            .resideOutsideOfPackages("com.simulator.persistence.sqlite..", "com.simulator.config..")
            .should()
            .dependOnClassesThat()
            .resideInAnyPackage(
                "java.sql..",
                "javax.sql..",
                "org.springframework.jdbc..",
                "org.flywaydb..",
                "org.sqlite..");

    rule.check(CLASSES);
  }

  @Test
  void transfer_objects_are_named_dto_and_live_in_request_or_response() {
    ArchRule namedDto =
        classes()
            .that()
            .resideInAnyPackage("com.simulator.api.request..", "com.simulator.api.response..")
            .and()
            .haveSimpleNameNotEndingWith("package-info")
            .should()
            .haveSimpleNameEndingWith("Dto");

    ArchRule placedInTransferPackages =
        classes()
            .that()
            .haveSimpleNameEndingWith("Dto")
            .should()
            .resideInAnyPackage("com.simulator.api.request..", "com.simulator.api.response..");

    namedDto.check(CLASSES);
    placedInTransferPackages.check(CLASSES);
  }

  @Test
  void service_exceptions_live_in_the_exceptions_package() {
    ArchRule onlyExceptionsInside =
        classes()
            .that()
            .resideInAPackage("com.simulator.service.exceptions..")
            .and()
            .haveSimpleNameNotEndingWith("package-info")
            .should()
            .beAssignableTo(Throwable.class);

    ArchRule noExceptionsOutside =
        classes()
            .that()
            .resideInAPackage("com.simulator.service..")
            .and()
            .areAssignableTo(Throwable.class)
            .should()
            .resideInAPackage("com.simulator.service.exceptions..");

    onlyExceptionsInside.check(CLASSES);
    noExceptionsOutside.check(CLASSES);
  }

  @Test
  void configuration_properties_live_in_a_properties_package() {
    ArchRule annotatedWithConfigurationProperties =
        classes()
            .that()
            .areAnnotatedWith(ConfigurationProperties.class)
            .should()
            .resideInAPackage("..properties..");

    ArchRule onlyConfigurationPropertiesInside =
        classes()
            .that()
            .resideInAPackage("com.simulator.service.properties..")
            .and()
            .haveSimpleNameNotEndingWith("package-info")
            .and()
            // Los records anidados forman parte de la clase anotada que Spring enlaza.
            .areTopLevelClasses()
            .should()
            .beAnnotatedWith(ConfigurationProperties.class);

    annotatedWithConfigurationProperties.check(CLASSES);
    onlyConfigurationPropertiesInside.check(CLASSES);
  }

  // Fija la dirección engine -> model: el modelo no puede volver a importar el motor.
  @Test
  void domain_model_does_not_depend_on_other_domain_packages() {
    ArchRule rule =
        noClasses()
            .that()
            .resideInAPackage("com.simulator.domain.model..")
            .should()
            .dependOnClassesThat(
                resideInAPackage("com.simulator.domain..")
                    .and(not(resideInAPackage("com.simulator.domain.model.."))));

    rule.check(CLASSES);
  }

  @Test
  void layered_architecture_is_respected() {
    ArchRule rule =
        layeredArchitecture()
            .consideringOnlyDependenciesInLayers()
            .layer("Api")
            .definedBy("com.simulator.api..")
            .layer("Service")
            .definedBy("com.simulator.service..")
            .layer("Domain")
            .definedBy("com.simulator.domain..")
            .layer("Persistence")
            .definedBy("com.simulator.persistence..")
            .layer("Config")
            .definedBy("com.simulator.config..")
            .whereLayer("Api")
            .mayOnlyAccessLayers("Service", "Domain")
            .whereLayer("Service")
            .mayOnlyAccessLayers("Domain", "Persistence")
            .whereLayer("Persistence")
            .mayOnlyAccessLayers("Domain")
            .whereLayer("Domain")
            .mayNotAccessAnyLayer();

    rule.check(CLASSES);
  }
}
