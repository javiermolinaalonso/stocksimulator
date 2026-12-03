package com.simulator.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.simulator.domain.strategy.TradingStrategy;
import com.simulator.domain.strategy.movingaverage.MovingAverageCrossoverStrategy;
import com.simulator.service.exceptions.UnknownStrategyException;
import com.simulator.support.ScriptedStrategy;
import java.util.List;
import org.junit.jupiter.api.Test;

class StrategyCatalogTest {

  private final ScriptedStrategy beta = ScriptedStrategy.withId("beta");
  private final ScriptedStrategy alpha = ScriptedStrategy.withId("alpha");
  private final StrategyCatalog catalog = new StrategyCatalog(List.of(beta, alpha));

  @Test
  void lists_descriptors_in_registration_order() {
    assertThat(catalog.descriptors()).containsExactly(beta.descriptor(), alpha.descriptor());
  }

  @Test
  void lists_the_moving_average_crossover_strategy() {
    MovingAverageCrossoverStrategy crossover =
        new MovingAverageCrossoverStrategy((candles, type, window) -> List.of());

    StrategyCatalog withCrossover = new StrategyCatalog(List.of(crossover));

    assertThat(withCrossover.descriptors()).containsExactly(crossover.descriptor());
    assertThat(withCrossover.find("ma-crossover")).isSameAs(crossover);
  }

  @Test
  void finds_strategy_by_id() {
    assertThat(catalog.find("alpha")).isSameAs(alpha);
    assertThat(catalog.find("beta")).isSameAs(beta);
  }

  @Test
  void unknown_id_throws_unknown_strategy() {
    assertThatThrownBy(() -> catalog.find("foo"))
        .isInstanceOf(UnknownStrategyException.class)
        .hasMessage("No existe la estrategia «foo»");
  }

  @Test
  void rejects_duplicated_ids() {
    List<TradingStrategy> duplicated =
        List.of(ScriptedStrategy.withId("same"), ScriptedStrategy.withId("same"));

    assertThatThrownBy(() -> new StrategyCatalog(duplicated))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void empty_catalog_is_allowed() {
    StrategyCatalog empty = new StrategyCatalog(List.of());

    assertThat(empty.descriptors()).isEmpty();
  }
}
