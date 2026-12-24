package com.simulator.domain.forecast.walkforward;

/** Cada corte excluido cuenta una sola vez; la falta de historia prevalece sobre la de futuro. */
public record Exclusions(int insufficientHistory, int insufficientFuture, int estimationFailed) {

  public int total() {
    return insufficientHistory + insufficientFuture + estimationFailed;
  }
}
