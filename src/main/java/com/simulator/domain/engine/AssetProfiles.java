package com.simulator.domain.engine;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/** Tabla de perfiles por tipo de activo: la única copia de estos números en el backend. */
public final class AssetProfiles {

  // Valores iniciales; se revisarán con #55 y #60. Los regímenes comparten salidas, niveles de
  // volatilidad e inclinaciones de deriva y solo cambian las duraciones: meses, bajistas más cortas
  // pero más volátiles, y poca persistencia para no regalar ventaja a las estrategias de tendencia.
  private static final List<List<Double>> REGIME_EXITS =
      List.of(List.of(0.0, 0.7, 0.3), List.of(0.6, 0.0, 0.4), List.of(0.3, 0.7, 0.0));
  private static final double[] REGIME_VOLATILITY_LEVELS = {0.8, 1.0, 1.8};
  private static final double[] REGIME_DRIFT_TILTS = {0.4, 0.0, -1.2};

  public static final AssetProfile GLOBAL_INDEX =
      new AssetProfile(
          "global-index", "Índice global", 0.07, 0.15, 0.03, 0.90, 0.10, 10, regimes(252, 105, 42));
  public static final AssetProfile SECTOR_INDEX =
      new AssetProfile(
          "sector-index",
          "Índice sectorial",
          0.08,
          0.20,
          0.04,
          0.89,
          0.08,
          8,
          regimes(210, 105, 63));
  public static final AssetProfile LARGE_CAP =
      new AssetProfile(
          "large-cap",
          "Acción de gran capitalización",
          0.08,
          0.25,
          0.05,
          0.88,
          0.06,
          7,
          regimes(189, 105, 63));
  public static final AssetProfile SMALL_CAP =
      new AssetProfile(
          "small-cap",
          "Acción de pequeña capitalización",
          0.10,
          0.40,
          0.08,
          0.85,
          0.04,
          6,
          regimes(147, 84, 84));

  private final List<AssetProfile> profiles;
  private final AssetProfile defaultProfile;

  public AssetProfiles(List<AssetProfile> profiles, AssetProfile defaultProfile) {
    if (profiles.isEmpty()) {
      throw new IllegalArgumentException("profiles must not be empty");
    }
    Set<String> ids = new HashSet<>();
    for (AssetProfile profile : profiles) {
      if (!ids.add(profile.id())) {
        throw new IllegalArgumentException("duplicated profile: " + profile.id());
      }
    }
    if (!profiles.contains(Objects.requireNonNull(defaultProfile, "defaultProfile"))) {
      throw new IllegalArgumentException("default profile is not listed: " + defaultProfile.id());
    }
    this.profiles = List.copyOf(profiles);
    this.defaultProfile = defaultProfile;
  }

  private static MarketRegimeChain regimes(int calmBull, int sideways, int volatileBear) {
    int[] durations = {calmBull, sideways, volatileBear};
    List<RegimeSpec> specs = new ArrayList<>();
    for (int i = 0; i < durations.length; i++) {
      specs.add(new RegimeSpec(durations[i], REGIME_VOLATILITY_LEVELS[i], REGIME_DRIFT_TILTS[i]));
    }
    return new MarketRegimeChain(specs, REGIME_EXITS);
  }

  public static AssetProfiles standard() {
    return new AssetProfiles(List.of(GLOBAL_INDEX, SECTOR_INDEX, LARGE_CAP, SMALL_CAP), LARGE_CAP);
  }

  public List<AssetProfile> all() {
    return profiles;
  }

  public AssetProfile defaultProfile() {
    return defaultProfile;
  }
}
