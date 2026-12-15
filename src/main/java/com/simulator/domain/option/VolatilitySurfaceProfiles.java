package com.simulator.domain.option;

import com.simulator.domain.engine.AssetProfiles;
import com.simulator.domain.model.PriceModelSettings;
import java.util.Map;
import java.util.Objects;

/** Tabla de parámetros de superficie por perfil de activo: la única copia de estos números. */
public final class VolatilitySurfaceProfiles {

  private final Map<String, VolatilitySurfaceParameters> byProfileId;
  private final VolatilitySurfaceParameters defaults;

  public VolatilitySurfaceProfiles(
      Map<String, VolatilitySurfaceParameters> byProfileId, VolatilitySurfaceParameters defaults) {
    this.byProfileId = Map.copyOf(byProfileId);
    this.defaults = Objects.requireNonNull(defaults, "defaults");
  }

  // Valores iniciales, como los de AssetProfiles; se calibrarán con #60. La prima y el skew de los
  // índices superan a los de las acciones sueltas, y κ da una vida media de la reversión de entre
  // seis semanas y dos meses.
  public static VolatilitySurfaceProfiles standard() {
    VolatilitySurfaceParameters largeCap = new VolatilitySurfaceParameters(0.02, 0.15, 5.0);
    return new VolatilitySurfaceProfiles(
        Map.of(
            AssetProfiles.GLOBAL_INDEX.id(), new VolatilitySurfaceParameters(0.03, 0.30, 4.0),
            AssetProfiles.SECTOR_INDEX.id(), new VolatilitySurfaceParameters(0.025, 0.25, 4.0),
            AssetProfiles.LARGE_CAP.id(), largeCap,
            AssetProfiles.SMALL_CAP.id(), new VolatilitySurfaceParameters(0.02, 0.10, 6.0)),
        largeCap);
  }

  public VolatilitySurfaceParameters parametersFor(PriceModelSettings settings) {
    return Objects.requireNonNull(settings, "settings")
        .assetProfile()
        .map(profileId -> {
          VolatilitySurfaceParameters parameters = byProfileId.get(profileId);
          if (parameters == null) {
            throw new IllegalArgumentException("unknown asset profile: " + profileId);
          }
          return parameters;
        })
        .orElse(defaults);
  }
}
