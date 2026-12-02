package com.simulator.domain.engine;

import java.util.random.RandomGenerator;
import java.util.random.RandomGeneratorFactory;

public final class SeededRandomProvider implements RandomProvider {

  private static final String ALGORITHM = "L64X128MixRandom";

  private final RandomGenerator generator;

  public SeededRandomProvider(long seed) {
    // Algoritmo especificado en java.util.random: misma semilla produce la misma secuencia en
    // cualquier JVM, a diferencia de SplittableRandom.
    this.generator = RandomGeneratorFactory.of(ALGORITHM).create(seed);
  }

  @Override
  public double nextDouble() {
    return generator.nextDouble();
  }

  @Override
  public double nextGaussian() {
    return generator.nextGaussian();
  }
}
