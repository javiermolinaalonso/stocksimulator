package com.simulator.domain.engine;

import static org.assertj.core.api.Assertions.assertThat;

import com.simulator.domain.model.Candle;
import com.simulator.domain.model.SimulatedPath;
import com.simulator.domain.model.SimulationConfig;
import com.simulator.domain.model.SimulationResult;
import com.simulator.support.TestSimulations;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;

// Los literales son la salida del motor anterior a #105 (commit d3913a9, con #104 ya integrado
// pero el motor sin cambios), que leía deriva 0.08 y volatilidad 0.25 de SimulationConfig. Fijan
// CA-2: con el modelo
// browniano el motor nuevo debe dar exactamente las mismas velas, sin tolerancia.
class SimulationEngineGoldenTest {

  private static final LocalDate START = LocalDate.of(2026, 1, 2);
  private static final SimulationEngine ENGINE = TestSimulations.engine();

  private static SimulationConfig config(int paths, int days) {
    return new SimulationConfig(
        "ACME",
        START,
        days,
        paths,
        TestSimulations.SEED,
        100.0,
        new GeometricBrownianMotionModel().settings(0.08, 0.25));
  }

  private static Candle candle(
      String date, double open, double high, double low, double close, long volume) {
    return new Candle(LocalDate.parse(date), open, high, low, close, volume);
  }

  private static List<List<Candle>> expectedShortPaths() {
    return List.of(
        List.of(
            candle(
                "2026-01-05",
                98.53154857187452,
                98.53154857187452,
                96.36689650251478,
                96.36689650251478,
                1649118),
            candle(
                "2026-01-06",
                96.8587591100946,
                97.0556176530019,
                95.90938617915667,
                96.29290436243515,
                2076691),
            candle(
                "2026-01-07",
                94.70318976579303,
                95.03183468119093,
                93.02212105581029,
                93.30240485928728,
                4087420),
            candle(
                "2026-01-08",
                94.97931855636962,
                94.97931855636962,
                93.66867281686771,
                94.2737718295107,
                1855915),
            candle(
                "2026-01-09",
                94.6166937551185,
                95.79194879632115,
                93.71126265272632,
                93.85307643968882,
                706420)),
        List.of(
            candle(
                "2026-01-05",
                100.22794364019825,
                102.25499556429,
                99.377027660637,
                101.85877759503751,
                1071110),
            candle(
                "2026-01-06",
                101.51263437209059,
                103.62163520316497,
                101.26953776563694,
                103.62163520316497,
                919582),
            candle(
                "2026-01-07",
                102.48557152725186,
                103.14838333881825,
                101.44710037060263,
                102.110216270905,
                652217),
            candle(
                "2026-01-08",
                102.11913198070087,
                102.38307602323766,
                101.01649565978975,
                101.37992893413607,
                252283),
            candle(
                "2026-01-09",
                102.62383079772088,
                103.10686889100224,
                101.37228128681572,
                102.23589090084822,
                988813)),
        List.of(
            candle(
                "2026-01-05",
                99.51973698964981,
                100.07924059111903,
                98.91293587423174,
                99.38618506523056,
                11576065),
            candle(
                "2026-01-06",
                98.06329388369053,
                98.06329388369053,
                96.62707113005334,
                96.62707113005334,
                11649416),
            candle(
                "2026-01-07",
                95.58759302014644,
                96.55428500372439,
                94.40736181207659,
                94.98449928026228,
                5277717),
            candle(
                "2026-01-08",
                93.94871676967853,
                94.06789501773217,
                92.88003792863026,
                93.45322752276118,
                8113508),
            candle(
                "2026-01-09",
                94.23452834745132,
                94.90173609898886,
                93.56646884561981,
                93.9704061424281,
                6397067)));
  }

  @Test
  void reproduces_the_gbm_candles_of_before_price_models() {
    SimulationResult result = ENGINE.simulate(TestSimulations.ID, config(3, 5));

    List<List<Candle>> expected = expectedShortPaths();
    assertThat(result.paths()).hasSize(expected.size());
    for (int i = 0; i < expected.size(); i++) {
      assertThat(result.paths().get(i).candles()).as("path %d", i).isEqualTo(expected.get(i));
    }
  }

  @Test
  void reproduces_long_gbm_paths_of_before_price_models() {
    List<Candle> expectedLast =
        List.of(
            candle(
                "2035-08-31",
                435.26792005827616,
                436.6035653884552,
                429.5136459434294,
                433.06204137806054,
                1822887),
            candle(
                "2035-08-31",
                168.1227280728051,
                168.1227280728051,
                165.0968928051496,
                165.38824987413136,
                687822));
    List<Long> expectedVolumeSums = List.of(6191573857L, 6309211692L);

    SimulationResult result = ENGINE.simulate(TestSimulations.ID, config(2, 2520));

    assertThat(result.paths()).hasSize(2);
    for (int i = 0; i < 2; i++) {
      SimulatedPath path = result.paths().get(i);
      assertThat(path.candles()).as("path %d", i).hasSize(2520);
      assertThat(path.candles().getLast())
          .as("last candle of path %d", i)
          .isEqualTo(expectedLast.get(i));
      assertThat(path.candles().stream().mapToLong(Candle::volume).sum())
          .as("volume sum of path %d", i)
          .isEqualTo(expectedVolumeSums.get(i));
    }
  }
}
