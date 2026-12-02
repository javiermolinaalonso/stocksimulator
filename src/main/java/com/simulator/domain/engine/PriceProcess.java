package com.simulator.domain.engine;

public interface PriceProcess {

  double logReturn(double dayFraction, RandomProvider random);
}
