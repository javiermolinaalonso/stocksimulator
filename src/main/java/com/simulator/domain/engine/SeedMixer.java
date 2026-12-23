package com.simulator.domain.engine;

public final class SeedMixer {

  private SeedMixer() {}

  // Cada parte se mezcla antes de sumar la siguiente: sumando directamente, (a + 1, b) y
  // (a, b + 1) darían la misma clave.
  public static long combine(long first, long... rest) {
    long mixed = mix(first);
    for (long part : rest) {
      mixed = mix(mixed + part);
    }
    return mixed;
  }

  // Finalizador de SplitMix64.
  private static long mix(long value) {
    long z = value;
    z ^= z >>> 30;
    z *= 0xbf58476d1ce4e5b9L;
    z ^= z >>> 27;
    z *= 0x94d049bb133111ebL;
    z ^= z >>> 31;
    return z;
  }
}
