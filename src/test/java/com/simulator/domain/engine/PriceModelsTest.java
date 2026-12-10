package com.simulator.domain.engine;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.simulator.domain.model.PriceModelSettings;
import com.simulator.domain.strategy.InvalidStrategyParameterException;
import com.simulator.domain.strategy.PercentParameter;
import com.simulator.domain.strategy.StrategyDescriptor;
import com.simulator.domain.strategy.StrategyParameters;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class PriceModelsTest {

  private static final Map<String, String> GBM_DEFAULTS =
      Map.of("annualDrift", "0.08", "annualVolatility", "0.25");

  private static final Map<String, String> GJR_GARCH_DEFAULTS =
      Map.of(
          "annualDrift", "0.08",
          "longRunVolatility", "0.25",
          "alpha", "0.05",
          "beta", "0.88",
          "gamma", "0.06",
          "degreesOfFreedom", "7.0");

  private final PriceModels models = PriceModels.standard();

  private record StubModel(String id) implements PriceModel {

    @Override
    public StrategyDescriptor descriptor() {
      return new StrategyDescriptor(
          id, "Modelo " + id, List.of(new PercentParameter("level", "Nivel", 0.5, 0.0, 1.0)));
    }

    @Override
    public PriceProcess startPath(StrategyParameters parameters) {
      return new GeometricBrownianMotion(0.0, parameters.decimal("level"));
    }

    @Override
    public double referenceAnnualVolatility(StrategyParameters parameters) {
      return parameters.decimal("level");
    }
  }

  @Test
  void standard_registry_lists_the_brownian_model_first_and_then_the_gjr_garch() {
    assertThat(models.descriptors())
        .containsExactly(
            new GeometricBrownianMotionModel().descriptor(), new GjrGarchModel().descriptor());
    assertThat(models.descriptors())
        .extracting(StrategyDescriptor::id)
        .containsExactly("gbm", "gjr-garch-t");
  }

  @Test
  void gjr_garch_settings_without_parameters_hold_the_six_defaults() {
    PriceModelSettings settings = models.settings("gjr-garch-t", Map.of());

    assertThat(settings).isEqualTo(new PriceModelSettings("gjr-garch-t", GJR_GARCH_DEFAULTS));
    assertThat(models.referenceAnnualVolatility(settings)).isEqualTo(0.25);
  }

  @Test
  void finds_a_model_by_id() {
    assertThat(models.find("gbm").descriptor().id()).isEqualTo("gbm");
  }

  @Test
  void rejects_an_unknown_model_id() {
    assertThatThrownBy(() -> models.find("foo"))
        .isInstanceOf(UnknownPriceModelException.class)
        .hasMessage("No existe el modelo «foo»");
  }

  @Test
  void rejects_duplicated_model_ids() {
    List<PriceModel> duplicated = List.of(new StubModel("a"), new StubModel("a"));

    assertThatThrownBy(() -> new PriceModels(duplicated))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void rejects_an_empty_registry() {
    assertThatThrownBy(() -> new PriceModels(List.of()))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void settings_without_parameters_hold_every_default() {
    assertThat(models.settings("gbm", Map.of()))
        .isEqualTo(new PriceModelSettings("gbm", GBM_DEFAULTS));
  }

  @Test
  void settings_store_the_canonical_text_of_each_value() {
    assertThat(models.settings("gbm", Map.of("annualDrift", " 0.080 ")).parameters())
        .containsEntry("annualDrift", "0.08");
  }

  @Test
  void settings_reject_a_value_out_of_range() {
    assertThatThrownBy(() -> models.settings("gbm", Map.of("annualVolatility", "2.5")))
        .isInstanceOfSatisfying(
            InvalidStrategyParameterException.class,
            e -> {
              assertThat(e.parameter()).isEqualTo("annualVolatility");
              assertThat(e).hasMessage("Debe estar entre 0 % y 200 %");
            });
  }

  @Test
  void settings_reject_an_unknown_parameter() {
    assertThatThrownBy(() -> models.settings("gbm", Map.of("foo", "1")))
        .isInstanceOfSatisfying(
            InvalidStrategyParameterException.class,
            e -> {
              assertThat(e.parameter()).isEqualTo("foo");
              assertThat(e).hasMessage("Parámetro desconocido");
            });
  }

  @Test
  void settings_reject_an_unknown_model() {
    assertThatThrownBy(() -> models.settings("foo", Map.of()))
        .isInstanceOf(UnknownPriceModelException.class);
  }

  @Test
  void default_settings_are_the_first_model_with_its_defaults() {
    assertThat(models.defaultSettings()).isEqualTo(models.settings("gbm", Map.of()));
  }

  @Test
  void reference_volatility_reads_the_settings() {
    PriceModelSettings settings = models.settings("gbm", Map.of("annualVolatility", "0.3"));

    assertThat(models.referenceAnnualVolatility(settings)).isEqualTo(0.3);
  }

  @Test
  void keeps_registration_order_and_the_first_model_is_the_default() {
    PriceModels registry = new PriceModels(List.of(new StubModel("b"), new StubModel("a")));

    assertThat(registry.descriptors()).extracting(StrategyDescriptor::id).containsExactly("b", "a");
    assertThat(registry.defaultSettings())
        .isEqualTo(new PriceModelSettings("b", Map.of("level", "0.5")));
  }
}
