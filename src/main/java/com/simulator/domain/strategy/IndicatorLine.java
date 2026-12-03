package com.simulator.domain.strategy;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/** Un valor {@code null} indica que el indicador aún no existe en esa vela. */
public record IndicatorLine(String label, List<Double> values) {

  public IndicatorLine {
    if (Objects.requireNonNull(label, "label").isBlank()) {
      throw new IllegalArgumentException("label must not be blank");
    }
    // List.copyOf rechaza null, que aquí es un valor legítimo.
    values = Collections.unmodifiableList(new ArrayList<>(values));
  }
}
