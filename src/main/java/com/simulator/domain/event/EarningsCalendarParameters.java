package com.simulator.domain.event;

import com.simulator.domain.engine.AssetProfiles;
import java.util.Set;

// El tipo «índice» se decide por id de perfil: así no se toca AssetProfile ni AssetProfiles.
public record EarningsCalendarParameters(
    int intervalSessions, double expectedMove, Set<String> indexProfileIds) {

  public EarningsCalendarParameters {
    if (intervalSessions < 1) {
      throw new IllegalArgumentException(
          "El intervalo entre resultados debe ser de al menos una sesión: " + intervalSessions);
    }
    // La negación rechaza también NaN, que falla toda comparación.
    if (!(expectedMove > 0 && expectedMove <= 1)) {
      throw new IllegalArgumentException(
          "El salto esperado debe estar entre 0 (excluido) y 1: " + expectedMove);
    }
    indexProfileIds = Set.copyOf(indexProfileIds);
  }

  // Un trimestre bursátil son 63 sesiones; el 5 % es un valor inicial hasta calibrarlo con #58.
  public static EarningsCalendarParameters standard() {
    return new EarningsCalendarParameters(
        63, 0.05, Set.of(AssetProfiles.GLOBAL_INDEX.id(), AssetProfiles.SECTOR_INDEX.id()));
  }
}
