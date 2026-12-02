package com.simulator.support;

import com.simulator.domain.engine.RandomProvider;

public final class FixedRandom implements RandomProvider {

  private final double uniform;
  private final double gaussian;

  public FixedRandom(double gaussian) {
    this(0.5, gaussian);
  }

  public FixedRandom(double uniform, double gaussian) {
    this.uniform = uniform;
    this.gaussian = gaussian;
  }

  @Override
  public double nextDouble() {
    return uniform;
  }

  @Override
  public double nextGaussian() {
    return gaussian;
  }
}
