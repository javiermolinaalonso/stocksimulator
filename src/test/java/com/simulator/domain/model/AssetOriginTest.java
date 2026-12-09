package com.simulator.domain.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

class AssetOriginTest {

  @Test
  void simulated_is_a_single_constant() {
    assertThat(AssetOrigin.SIMULATED).isInstanceOf(AssetOrigin.Simulated.class);
  }

  @Test
  void imported_keeps_symbol_name_and_currency() {
    AssetOrigin.Imported origin =
        new AssetOrigin.Imported("SAN.MC", "Banco Santander, S.A.", "EUR");

    assertThat(origin.symbol()).isEqualTo("SAN.MC");
    assertThat(origin.name()).isEqualTo("Banco Santander, S.A.");
    assertThat(origin.currency()).isEqualTo("EUR");
  }

  @Test
  void imported_accepts_a_missing_currency() {
    AssetOrigin.Imported origin = new AssetOrigin.Imported("SAN.MC", "Banco Santander, S.A.", null);

    assertThat(origin.currency()).isNull();
  }

  @ParameterizedTest
  @MethodSource("blankSymbolOrName")
  void imported_rejects_blank_symbol_or_name(String symbol, String name) {
    assertThatThrownBy(() -> new AssetOrigin.Imported(symbol, name, "EUR"))
        .isInstanceOf(IllegalArgumentException.class);
  }

  static Stream<Arguments> blankSymbolOrName() {
    return Stream.of(null, "", "  ")
        .flatMap(blank ->
            Stream.of(Arguments.of(blank, "Banco Santander, S.A."), Arguments.of("SAN.MC", blank)));
  }
}
