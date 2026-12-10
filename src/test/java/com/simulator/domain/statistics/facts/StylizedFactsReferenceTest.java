package com.simulator.domain.statistics.facts;

import static com.simulator.domain.statistics.facts.StylizedFactsTest.section;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import com.simulator.domain.model.Candle;
import com.simulator.support.TestCandles;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

// CA-13 de #55: el browniano actual (semilla 42, deriva 0,08, volatilidad 0,25) debe dar la
// referencia de un paseo aleatorio gaussiano. Las tolerancias son ≈ 5 errores típicos de la
// media de 100 caminos de n = 2519 rendimientos; no se relajan sin justificarlo en el PR.
class StylizedFactsReferenceTest {

  private static final int PATHS = 100;

  private static final int CANDLES = 2520;

  private static final double VOLATILITY = 0.25;

  private static final double DRIFT = 0.08;

  // Fracción de la varianza diaria que el motor asigna a la apertura (OVERNIGHT_FRACTION de
  // SimulationEngine, no visible desde este paquete).
  private static final double OVERNIGHT_FRACTION = 0.35;

  private static final List<List<Candle>> PATH_CANDLES = TestCandles.simulated(PATHS, CANDLES);

  private static final StylizedFacts MEAN = StylizedFacts.of(PATH_CANDLES);

  @Test
  void long_sample_with_its_band() {
    assertThat(MEAN.returns()).isEqualTo(2519);
    assertThat(MEAN.shortSample()).isFalse();
    assertThat(section(MEAN, ReturnMemory.class).band())
        .isCloseTo(1.96 / Math.sqrt(2519), within(1e-12))
        .isCloseTo(0.03905, within(1e-5));
  }

  @Test
  void returns_are_gaussian() {
    ReturnDistribution distribution = section(MEAN, ReturnDistribution.class);

    // ET por camino √(24/n) = 0,098 → 0,0098 en la media; sesgo −6/(n+1) ≈ −0,002.
    assertThat(distribution.kurtosis()).isCloseTo(3, within(0.05));
    // ET por camino √(6/n) = 0,049 → 0,0049 en la media.
    assertThat(distribution.skewness()).isCloseTo(0, within(0.025));
    // 251 900 días: ET √(p(1 − p)/N) = 1,0e-4.
    assertThat(distribution.tailShare())
        .isCloseTo(ReturnDistribution.NORMAL_TAIL_SHARE, within(0.0005));
  }

  @Test
  void volatility_and_drift_match_the_parameters() {
    ReturnDistribution distribution = section(MEAN, ReturnDistribution.class);

    // ET ≈ 0,25/√(2n)/10 = 0,00035.
    assertThat(distribution.annualizedVolatility()).isCloseTo(VOLATILITY, within(0.002));
    // Media logarítmica μ − σ²/2 = 0,04875; ET σ/√(10 años · 100 caminos) = 0,0079.
    assertThat(distribution.annualizedMean())
        .isCloseTo(DRIFT - VOLATILITY * VOLATILITY / 2, within(0.04));
  }

  @Test
  void returns_have_no_memory() {
    ReturnMemory memory = section(MEAN, ReturnMemory.class);
    double band = memory.band();

    // ET de la media de 100 caminos ≈ 1/√(100·n) = 0,002: |ρ| < 0,01 son 5 ET, más estricto que
    // la banda de un camino.
    Stream.of(memory.returnAutocorrelations(), memory.absoluteAutocorrelations())
        .flatMap(List::stream)
        .forEach(rho -> assertThat(rho).isBetween(-band, band).isCloseTo(0, within(0.01)));
  }

  @Test
  void returns_have_no_leverage() {
    // ET ≈ 1/√(100·n) = 0,002, como la autocorrelación.
    assertThat(section(MEAN, LeverageEffect.class).correlations())
        .hasSize(10)
        .allSatisfy(value -> assertThat(value).isCloseTo(0, within(0.01)));
  }

  @Test
  void gaps_carry_the_overnight_variance() {
    GapsAndVolume gaps = section(MEAN, GapsAndVolume.class);

    // σ·√(0,35/252) = 0,009317; ET ≈ 1,3e-5.
    assertThat(gaps.gapStandardDeviation())
        .isCloseTo(VOLATILITY * Math.sqrt(OVERNIGHT_FRACTION / 252), within(1e-4));
    // Como la curtosis de los rendimientos.
    assertThat(gaps.gapKurtosis()).isCloseTo(3, within(0.05));
  }

  @Test
  void volume_follows_absolute_returns() {
    // El motor sube el volumen con |gap| y |r|; la estimación teórica es ≈ 0,2.
    assertThat(section(MEAN, GapsAndVolume.class).volumeCorrelation()).isGreaterThan(0.1);
  }

  @Test
  void bands_are_calibrated() {
    // Cada camino por separado: bajo ruido blanco, ≈ 5 % de los 2000 pares (camino, retardo) caen
    // fuera de ±1,96/√n. ET √(0,05·0,95/2000) = 0,0049; [0,025; 0,075] son ≈ 5 ET.
    long outside = 0;
    long total = 0;
    for (List<Candle> path : PATH_CANDLES) {
      ReturnMemory memory = section(StylizedFacts.of(List.of(path)), ReturnMemory.class);
      for (double rho : memory.returnAutocorrelations()) {
        total++;
        if (Math.abs(rho) > memory.band()) {
          outside++;
        }
      }
    }

    assertThat(total).isEqualTo(2000);
    assertThat((double) outside / total).isBetween(0.025, 0.075);
  }
}
