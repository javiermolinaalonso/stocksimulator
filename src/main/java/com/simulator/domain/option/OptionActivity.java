package com.simulator.domain.option;

import com.simulator.domain.engine.RandomProvider;
import java.time.LocalDate;
import java.util.Objects;
import java.util.UUID;
import java.util.function.LongFunction;

final class OptionActivity {

  private final OptionActivityParameters parameters;
  private final LongFunction<RandomProvider> randomFactory;

  OptionActivity(OptionActivityParameters parameters, LongFunction<RandomProvider> randomFactory) {
    this.parameters = Objects.requireNonNull(parameters, "Los parámetros de actividad");
    this.randomFactory = Objects.requireNonNull(randomFactory, "La factoría de aleatoriedad");
  }

  // El strike no entra en la clave: con un ruido por strike la actividad no decrecería al alejarse
  // del ATM. El ruido es común a todos los strikes de un vencimiento y tipo.
  ActivityLevels levels(
      long scenarioSeed,
      LocalDate session,
      LocalDate expiry,
      OptionType type,
      long underlyingVolume,
      double years) {
    if (underlyingVolume < 0) {
      throw new IllegalArgumentException(
          "El volumen del subyacente no puede ser negativo: " + underlyingVolume);
    }
    VolatilitySurfaceParameters.requireNonNegative(years, "El plazo en años");
    RandomProvider random = randomFactory.apply(contractSeed(scenarioSeed, session, expiry, type));
    // El orden de los sorteos forma parte del contrato de reproducibilidad.
    double volumeNoise = noise(random.nextGaussian());
    double openInterestNoise = noise(random.nextGaussian());

    double tenorDecay = Math.exp(-years / parameters.tenorScaleYears());
    double atmVolume = underlyingVolume * parameters.volumeRatio() * tenorDecay * volumeNoise;
    double atmOpenInterest = underlyingVolume * parameters.openInterestRatio() * openInterestNoise;
    return new ActivityLevels(atmVolume, atmOpenInterest, parameters.distanceDecay());
  }

  // La identidad es la del activo y el camino, no la del modelo que lo generó: un ticker real
  // conserva su id al reimportarse. Cada parte se mezcla antes de sumar la siguiente por la misma
  // razón que en contractSeed.
  static long scenarioSeed(UUID assetId, int pathIndex) {
    Objects.requireNonNull(assetId, "El id del activo");
    long mixed = mix(assetId.getMostSignificantBits());
    mixed = mix(mixed + assetId.getLeastSignificantBits());
    return mix(mixed + pathIndex);
  }

  // La semilla se mezcla antes de sumar la sesión: sumando directamente, (semilla + 1, sesión) y
  // (semilla, sesión + 1) darían la misma clave.
  static long contractSeed(
      long scenarioSeed, LocalDate session, LocalDate expiry, OptionType type) {
    Objects.requireNonNull(session, "La sesión");
    Objects.requireNonNull(expiry, "El vencimiento");
    Objects.requireNonNull(type, "El tipo de opción");
    long mixed = mix(scenarioSeed);
    mixed = mix(mixed + session.toEpochDay());
    mixed = mix(mixed + expiry.toEpochDay());
    return mix(mixed + type.ordinal());
  }

  // La corrección -η²/2 deja el ruido lognormal con media 1 (E[exp(ηg)] = exp(η²/2)).
  private double noise(double gaussian) {
    double volatility = parameters.noiseVolatility();
    return Math.exp(volatility * gaussian - volatility * volatility / 2);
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
