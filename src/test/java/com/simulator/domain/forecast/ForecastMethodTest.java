package com.simulator.domain.forecast;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.simulator.domain.engine.PriceModels;
import com.simulator.domain.engine.UnknownPriceModelException;
import com.simulator.domain.strategy.StrategyDescriptor;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class ForecastMethodTest {

  @ParameterizedTest
  @CsvSource({"gbm, GBM, 60", "gjr-garch-t, GJR_GARCH_T, 252"})
  void finds_methods_by_catalog_id(String id, ForecastMethod expected, int minimumSessions) {
    ForecastMethod method = ForecastMethod.of(id);

    assertThat(method).isEqualTo(expected);
    assertThat(method.id()).isEqualTo(id);
    assertThat(method.minimumSessions()).isEqualTo(minimumSessions);
    assertThat(PriceModels.standard().descriptors())
        .extracting(StrategyDescriptor::id)
        .contains(method.id());
  }

  @Test
  void rejects_an_unknown_id() {
    assertThatThrownBy(() -> ForecastMethod.of("ewma"))
        .isInstanceOf(UnknownPriceModelException.class);
  }
}
