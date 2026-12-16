package com.simulator.service;

import com.simulator.domain.calibration.CalibrationResult;
import com.simulator.domain.calibration.CalibrationSample;
import com.simulator.domain.calibration.SurfaceCalibration;
import com.simulator.domain.model.AssetOrigin;
import com.simulator.domain.model.Candle;
import com.simulator.domain.model.SimulationResult;
import com.simulator.domain.port.MarketSnapshotRepository;
import com.simulator.domain.rates.RateCurve;
import com.simulator.service.properties.CalibrationProperties;
import com.simulator.service.properties.OptionSurfaceProperties;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

public class CalibrationService {

  private final MarketSnapshotRepository snapshots;
  private final SimulationService simulations;
  private final RateCurveService rates;
  private final OptionSurfaceProperties surface;
  private final CalibrationProperties properties;
  private final SurfaceCalibration calibration;

  public CalibrationService(
      MarketSnapshotRepository snapshots,
      SimulationService simulations,
      RateCurveService rates,
      OptionSurfaceProperties surface,
      CalibrationProperties properties) {
    this.snapshots = snapshots;
    this.simulations = simulations;
    this.rates = rates;
    this.surface = surface;
    this.properties = properties;
    this.calibration = new SurfaceCalibration(properties.screen());
  }

  public CalibrationReport report() {
    Map<String, List<Candle>> candles = candlesBySymbol();
    List<CalibrationSample> samples =
        snapshots.findAll().stream()
            .map(snapshot ->
                new CalibrationSample(
                    snapshot,
                    candles.getOrDefault(key(snapshot.symbol()), List.of()),
                    rates.at(snapshot.date())))
            .toList();
    Set<String> fitSymbols = fitSymbolsIn(samples);
    CalibrationResult result =
        calibration.calibrate(
            samples, fitSymbols, properties.grid().toCalibrationGrid(), surface.profile());

    // El tipo no se calibra, se mide: el perfil calibrado se reevalúa con el tipo plano de reserva.
    RateCurve fallback = rates.fallback();
    Map<Boolean, List<CalibrationSample>> flat =
        samples.stream()
            .map(sample -> new CalibrationSample(sample.snapshot(), sample.candles(), fallback))
            .collect(
                Collectors.partitioningBy(
                    sample -> fitSymbols.contains(sample.snapshot().symbol())));
    return new CalibrationReport(
        result,
        calibration.evaluate(flat.get(true), result.best()),
        calibration.evaluate(flat.get(false), result.best()),
        fallback.nodes().getFirst().rate(),
        properties.fitSymbols());
  }

  // El símbolo de una instantánea y el de una serie importada pueden diferir en mayúsculas.
  private static String key(String symbol) {
    return symbol.toUpperCase(Locale.ROOT);
  }

  // Sin velas la instantánea sigue en el informe: la comparación la marca NO_CANDLE_AT_DATE.
  private Map<String, List<Candle>> candlesBySymbol() {
    Map<String, List<Candle>> candles = new HashMap<>();
    for (SimulationResult result : simulations.findAll()) {
      if (result.origin() instanceof AssetOrigin.Imported origin) {
        candles.putIfAbsent(key(origin.symbol()), result.paths().getFirst().candles());
      }
    }
    return candles;
  }

  // El dominio compara los símbolos tal cual: se le pasan los de las instantáneas, no los
  // configurados, para que "spy" y "SPY" cuenten como el mismo activo de ajuste.
  private Set<String> fitSymbolsIn(List<CalibrationSample> samples) {
    Set<String> configured =
        properties.fitSymbols().stream().map(CalibrationService::key).collect(Collectors.toSet());
    return samples.stream()
        .map(sample -> sample.snapshot().symbol())
        .filter(symbol -> configured.contains(key(symbol)))
        .collect(Collectors.toSet());
  }
}
