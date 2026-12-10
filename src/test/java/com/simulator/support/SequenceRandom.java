package com.simulator.support;

import com.simulator.domain.engine.RandomProvider;

public final class SequenceRandom implements RandomProvider {

  private final double[] values;
  private int next;

  public SequenceRandom(double... values) {
    this.values = values.clone();
  }

  @Override
  public double nextDouble() {
    if (next >= values.length) {
      throw new IllegalStateException(
          "The scripted sequence of " + values.length + " is exhausted");
    }
    return values[next++];
  }

  @Override
  public double nextGaussian() {
    throw new UnsupportedOperationException("This source only scripts nextDouble()");
  }
}
