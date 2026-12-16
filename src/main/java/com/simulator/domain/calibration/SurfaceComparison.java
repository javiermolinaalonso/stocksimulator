package com.simulator.domain.calibration;

import com.simulator.domain.model.Candle;
import com.simulator.domain.option.CandleVolatility;
import com.simulator.domain.option.ImpliedVolatilitySurface;
import com.simulator.domain.option.ImpliedVolatilitySurfaces;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;

public final class SurfaceComparison {

  private SurfaceComparison() {}

  public static SnapshotComparison compare(
      PreparedSnapshot prepared, List<Candle> candles, ImpliedVolatilitySurfaces surfaces) {
    Objects.requireNonNull(prepared, "prepared");
    Objects.requireNonNull(candles, "candles");
    Objects.requireNonNull(surfaces, "surfaces");

    int session = sessionOf(prepared.date(), candles);
    if (session < 0) {
      return result(prepared, SnapshotStatus.NO_CANDLE_AT_DATE, List.of());
    }
    if (session < CandleVolatility.HISTORY_SESSIONS) {
      return result(prepared, SnapshotStatus.INSUFFICIENT_HISTORY, List.of());
    }
    // subList corta en la fecha de la instantánea: nada posterior puede llegar a la superficie.
    // Sin eventos programados se compara la superficie base, que es lo que el perfil calibra.
    ImpliedVolatilitySurface surface =
        surfaces.at(candles.subList(0, session + 1), session, List.of());
    List<ContractComparison> contracts =
        prepared.contracts().stream()
            .map(contract ->
                new ContractComparison(
                    contract,
                    surface.volatility(prepared.spot(), contract.strike(), contract.expiry(), 0)))
            .toList();
    return result(prepared, SnapshotStatus.COMPARED, contracts);
  }

  private static int sessionOf(LocalDate date, List<Candle> candles) {
    for (int i = 0; i < candles.size(); i++) {
      if (candles.get(i).date().equals(date)) {
        return i;
      }
    }
    return -1;
  }

  private static SnapshotComparison result(
      PreparedSnapshot prepared, SnapshotStatus status, List<ContractComparison> contracts) {
    return new SnapshotComparison(
        prepared.symbol(),
        prepared.date(),
        status,
        prepared.dividendYield(),
        prepared.marketDividend(),
        contracts,
        prepared.exclusions());
  }
}
