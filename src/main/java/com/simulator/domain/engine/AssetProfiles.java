package com.simulator.domain.engine;

import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/** Tabla de perfiles por tipo de activo: la única copia de estos números en el backend. */
public final class AssetProfiles {

  // Valores iniciales; se revisarán con #55 y #60.
  public static final AssetProfile GLOBAL_INDEX =
      new AssetProfile("global-index", "Índice global", 0.07, 0.15, 0.03, 0.90, 0.10, 10);
  public static final AssetProfile SECTOR_INDEX =
      new AssetProfile("sector-index", "Índice sectorial", 0.08, 0.20, 0.04, 0.89, 0.08, 8);
  public static final AssetProfile LARGE_CAP =
      new AssetProfile(
          "large-cap", "Acción de gran capitalización", 0.08, 0.25, 0.05, 0.88, 0.06, 7);
  public static final AssetProfile SMALL_CAP =
      new AssetProfile(
          "small-cap", "Acción de pequeña capitalización", 0.10, 0.40, 0.08, 0.85, 0.04, 6);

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
