package com.simulator;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import org.junit.jupiter.api.Test;

/** Guarda de CA-1: la cadena de opciones no depende del modelo de generación ni de trazar rutas. */
class OptionVolatilitySourceTest {

  private static final JavaClasses CLASSES =
      new ClassFileImporter()
          .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
          .importPackages("com.simulator");

  @Test
  void option_chain_does_not_depend_on_the_generation_model() {
    noClasses()
        .that()
        .resideInAPackage("com.simulator.domain.option..")
        .should()
        .dependOnClassesThat()
        .haveSimpleName("PriceModels")
        .orShould()
        .dependOnClassesThat()
        .haveSimpleName("SimulationEngine")
        .orShould()
        .dependOnClassesThat()
        .haveSimpleName("PathWithVolatility")
        .orShould()
        .dependOnClassesThat()
        .haveSimpleName("SimulationConfig")
        .check(CLASSES);
  }

  @Test
  void calibration_does_not_depend_on_the_generation_model() {
    noClasses()
        .that()
        .resideInAPackage("com.simulator.domain.calibration..")
        .should()
        .dependOnClassesThat()
        .haveSimpleName("PriceModels")
        .orShould()
        .dependOnClassesThat()
        .haveSimpleName("SimulationEngine")
        .orShould()
        .dependOnClassesThat()
        .haveSimpleName("PathWithVolatility")
        .orShould()
        .dependOnClassesThat()
        .haveSimpleName("SimulationConfig")
        .orShould()
        .dependOnClassesThat()
        .haveSimpleName("RandomProvider")
        .check(CLASSES);
  }

  @Test
  void option_chain_service_does_not_trace_paths() {
    noClasses()
        .that()
        .haveFullyQualifiedName("com.simulator.service.OptionChainService")
        .should()
        .dependOnClassesThat()
        .haveSimpleName("SimulationEngine")
        .orShould()
        .dependOnClassesThat()
        .haveSimpleName("PathWithVolatility")
        .check(CLASSES);
  }
}
