package com.simulator.domain.calibration;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class ExclusionReasonTest {

  @Test
  void lists_reasons_in_screening_order() {
    assertThat(ExclusionReason.values())
        .containsExactly(
            ExclusionReason.EXPIRED,
            ExclusionReason.ZERO_PRICE,
            ExclusionReason.CROSSED,
            ExclusionReason.WIDE_SPREAD,
            ExclusionReason.ARBITRAGE_BOUNDS,
            ExclusionReason.VOLATILITY_OUT_OF_RANGE);
  }

  @Test
  void labels_each_reason_in_spanish() {
    assertThat(ExclusionReason.values())
        .extracting(ExclusionReason::label)
        .containsExactly(
            "vencido",
            "bid o ask a cero",
            "bid mayor que ask",
            "horquilla por encima del umbral",
            "fuera de los límites de no arbitraje",
            "IV fuera del rango del solver");
  }
}
