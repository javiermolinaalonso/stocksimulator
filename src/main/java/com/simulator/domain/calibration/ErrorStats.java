package com.simulator.domain.calibration;

import java.util.List;

// Las diferencias (motor - mercado) están en fracción de volatilidad: 0,01 es un punto de IV.
public record ErrorStats(
    int count, double meanBias, double meanAbsoluteError, double vegaWeightedSquaredError) {

  public static final ErrorStats EMPTY = new ErrorStats(0, 0.0, 0.0, 0.0);

  public static ErrorStats of(List<ContractComparison> comparisons) {
    if (comparisons.isEmpty()) {
      return EMPTY;
    }
    double sumDifference = 0.0;
    double sumAbsoluteDifference = 0.0;
    double sumVega = 0.0;
    double sumVegaSquaredDifference = 0.0;
    for (ContractComparison comparison : comparisons) {
      double difference = comparison.difference();
      double vega = comparison.contract().vega();
      sumDifference += difference;
      sumAbsoluteDifference += Math.abs(difference);
      sumVega += vega;
      sumVegaSquaredDifference += vega * difference * difference;
    }
    int count = comparisons.size();
    // Con vega total nula no hay peso con el que promediar: el error ponderado se define como 0.
    double weighted = sumVega > 0.0 ? sumVegaSquaredDifference / sumVega : 0.0;
    return new ErrorStats(count, sumDifference / count, sumAbsoluteDifference / count, weighted);
  }
}
