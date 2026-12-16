package com.simulator.domain.calibration;

public record ContractComparison(PreparedContract contract, double engineVolatility) {

  public double difference() {
    return engineVolatility - contract.marketVolatility();
  }
}
