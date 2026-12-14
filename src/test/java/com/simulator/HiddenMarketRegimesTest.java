package com.simulator;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static org.assertj.core.api.Assertions.assertThat;

import com.simulator.api.mappers.PriceModelMapper;
import com.simulator.api.response.AssetProfileDto;
import com.simulator.api.response.GenerationModelDto;
import com.simulator.api.response.PriceModelDto;
import com.simulator.domain.engine.PriceModels;
import com.simulator.domain.model.PriceModelSettings;
import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import java.io.IOException;
import java.lang.reflect.RecordComponent;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

/** Guarda de CA-2: los regímenes son internos y nada de ellos llega a la API. */
class HiddenMarketRegimesTest {

  private static final JavaClasses CLASSES =
      new ClassFileImporter()
          .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
          .importPackages("com.simulator");

  private static final Pattern FORBIDDEN =
      Pattern.compile("(?i).*(regime|markov|transition|stationary|duration|assetprofile).*");

  private static final List<String> FORBIDDEN_WORDS =
      List.of(
          "regime",
          "régimen",
          "regimen",
          "markov",
          "transition",
          "stationary",
          "duration",
          "matrix",
          "matriz",
          "estacionaria",
          "transicion",
          "transición",
          // AssetProfileDto es público desde #115; solo el id interno del perfil no debe viajar.
          "assetprofileid");

  @Test
  void api_does_not_depend_on_regime_types() {
    noClasses()
        .that()
        .resideInAPackage("com.simulator.api..")
        .should()
        .dependOnClassesThat()
        .haveSimpleNameStartingWith("MarketRegime")
        .orShould()
        .dependOnClassesThat()
        .haveSimpleName("RegimeSpec")
        .orShould()
        .dependOnClassesThat()
        .haveSimpleName("RegimeSwitchingProcess")
        .orShould()
        .dependOnClassesThat()
        .haveSimpleName("RegimeAwarePriceModel")
        .check(CLASSES);
  }

  @Test
  void no_dto_component_talks_about_regimes() {
    List<String> offending =
        CLASSES.stream()
            .filter(c ->
                c.getPackageName().equals("com.simulator.api.request")
                    || c.getPackageName().equals("com.simulator.api.response"))
            .filter(JavaClass::isRecord)
            .flatMap(c -> Arrays.stream(c.reflect().getRecordComponents()))
            .map(RecordComponent::getName)
            .filter(name -> FORBIDDEN.matcher(name).matches())
            .toList();

    assertThat(offending).isEmpty();
  }

  @Test
  void asset_profiles_publish_only_id_name_and_values() {
    assertThat(componentNames(AssetProfileDto.class)).containsExactly("id", "name", "values");
    assertThat(componentNames(PriceModelDto.class))
        .containsExactly("id", "name", "parameters", "defaultProfileId", "profiles");
  }

  @Test
  void generation_model_does_not_expose_the_asset_profile() {
    PriceModels models = PriceModels.standard();
    PriceModelSettings tagged = models.defaultSettings();
    PriceModelSettings plain = new PriceModelSettings(tagged.modelId(), tagged.parameters());

    assertThat(componentNames(GenerationModelDto.class))
        .containsExactly("id", "name", "referenceVolatility", "parameters");
    assertThat(PriceModelMapper.toGenerationModel(tagged, models))
        .isEqualTo(PriceModelMapper.toGenerationModel(plain, models));
  }

  @Test
  void openapi_snapshot_mentions_no_regimes() throws IOException {
    String snapshot =
        Files.readString(Path.of("docs/api/openapi.json"), StandardCharsets.UTF_8)
            .toLowerCase(Locale.ROOT);

    assertThat(FORBIDDEN_WORDS).noneMatch(snapshot::contains);
  }

  private static List<String> componentNames(Class<?> record) {
    return Arrays.stream(record.getRecordComponents()).map(RecordComponent::getName).toList();
  }
}
