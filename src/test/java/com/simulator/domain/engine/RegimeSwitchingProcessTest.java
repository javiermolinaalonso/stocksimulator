package com.simulator.domain.engine;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.simulator.domain.strategy.StrategyParameters;
import com.simulator.support.SequenceRandom;
import com.simulator.support.TestMarketRegimes;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class RegimeSwitchingProcessTest {

  private static final double STATIONARY_CALM_BULL = 13608.0 / 26817.0;
  private static final int SESSIONS = 2520;

  private final MarketRegimeChain chain = TestMarketRegimes.chain();

  private static final class ScriptedRegimeProcess implements PriceProcess {
    private final double returnPerDayFraction;
    private final double volatility;
    private int endedSessions;
    private RandomProvider lastRandom;

    ScriptedRegimeProcess(double returnPerDayFraction, double volatility) {
      this.returnPerDayFraction = returnPerDayFraction;
      this.volatility = volatility;
    }

    @Override
    public double logReturn(double dayFraction, RandomProvider random) {
      lastRandom = random;
      return returnPerDayFraction * dayFraction;
    }

    @Override
    public double dailyLogVolatility() {
      return volatility;
    }

    @Override
    public void endSession() {
      endedSessions++;
    }
  }

  private final ScriptedRegimeProcess bull = new ScriptedRegimeProcess(0.01, 0.1);
  private final ScriptedRegimeProcess sideways = new ScriptedRegimeProcess(0.02, 0.2);
  private final ScriptedRegimeProcess bear = new ScriptedRegimeProcess(0.03, 0.3);

  private Map<MarketRegime, PriceProcess> processes() {
    Map<MarketRegime, PriceProcess> processes = new EnumMap<>(MarketRegime.class);
    processes.put(MarketRegime.CALM_BULL, bull);
    processes.put(MarketRegime.SIDEWAYS, sideways);
    processes.put(MarketRegime.VOLATILE_BEAR, bear);
    return processes;
  }

  @Test
  void starts_in_the_regime_drawn_from_the_stationary_distribution() {
    SequenceRandom random = new SequenceRandom(STATIONARY_CALM_BULL + 1e-9);

    RegimeSwitchingProcess process = new RegimeSwitchingProcess(chain, processes(), random);

    assertThat(process.regime()).isEqualTo(MarketRegime.SIDEWAYS);
    assertThatThrownBy(random::nextDouble).isInstanceOf(IllegalStateException.class);
  }

  @Test
  void delegates_returns_and_volatility_to_the_current_regime() {
    RandomProvider pathRandom = new SequenceRandom(0.0);
    RandomProvider callRandom = new SequenceRandom();
    RegimeSwitchingProcess process = new RegimeSwitchingProcess(chain, processes(), pathRandom);

    assertThat(process.logReturn(0.35, callRandom)).isEqualTo(0.01 * 0.35);
    assertThat(process.dailyLogVolatility()).isEqualTo(0.1);
    assertThat(bull.lastRandom).isSameAs(callRandom);
  }

  @Test
  void switches_regime_only_at_end_of_session_with_one_uniform() {
    RandomProvider random = new SequenceRandom(0.0, Math.nextDown(1.0));
    RegimeSwitchingProcess process = new RegimeSwitchingProcess(chain, processes(), random);

    process.logReturn(0.35, random);
    process.logReturn(0.65, random);
    assertThat(process.regime()).isEqualTo(MarketRegime.CALM_BULL);

    process.endSession();

    assertThat(process.regime()).isEqualTo(MarketRegime.VOLATILE_BEAR);
    assertThat(process.dailyLogVolatility()).isEqualTo(0.3);
    assertThatThrownBy(random::nextDouble).isInstanceOf(IllegalStateException.class);
  }

  @Test
  void ends_the_session_of_the_active_process_before_switching() {
    RandomProvider random = new SequenceRandom(0.0, Math.nextDown(1.0));
    RegimeSwitchingProcess process = new RegimeSwitchingProcess(chain, processes(), random);

    process.endSession();

    assertThat(bull.endedSessions).isEqualTo(1);
    assertThat(sideways.endedSessions).isZero();
    assertThat(bear.endedSessions).isZero();
  }

  @Test
  void rejects_a_missing_regime_process() {
    Map<MarketRegime, PriceProcess> incomplete = processes();
    incomplete.remove(MarketRegime.VOLATILE_BEAR);
    RandomProvider random = new SequenceRandom(0.0);

    assertThatThrownBy(() -> new RegimeSwitchingProcess(chain, incomplete, random))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void rejects_null_collaborators() {
    RandomProvider random = new SequenceRandom(0.0);

    assertThatThrownBy(() -> new RegimeSwitchingProcess(null, processes(), random))
        .isInstanceOf(NullPointerException.class);
    assertThatThrownBy(() -> new RegimeSwitchingProcess(chain, null, random))
        .isInstanceOf(NullPointerException.class);
    assertThatThrownBy(() -> new RegimeSwitchingProcess(chain, processes(), null))
        .isInstanceOf(NullPointerException.class);
  }

  @Test
  void same_seed_gives_the_same_regime_path() {
    double[] first = trace();
    double[] second = trace();

    assertThat(first).hasSize(SESSIONS * 3);
    assertThat(second).containsExactly(first);
    assertThat(first).contains(0.1, 0.2, 0.3);
  }

  @Test
  void splitting_starts_each_regime_with_its_share_of_drift_and_volatility() {
    List<double[]> calls = new ArrayList<>();
    RegimeSwitchingProcess process =
        RegimeSwitchingProcess.splitting(
            chain,
            0.08,
            0.25,
            (drift, volatility) -> {
              calls.add(new double[] {drift, volatility});
              return new ScriptedRegimeProcess(drift, volatility);
            },
            new SequenceRandom(0.7));

    assertThat(calls).hasSize(MarketRegime.values().length);
    for (MarketRegime regime : MarketRegime.values()) {
      double[] call = calls.get(regime.ordinal());
      assertThat(call[0]).isEqualTo(chain.regimeDrift(regime, 0.08, 0.25));
      assertThat(call[1]).isEqualTo(chain.regimeVolatility(regime, 0.25));
    }
    assertThat(process.regime()).isEqualTo(MarketRegime.SIDEWAYS);
    assertThat(process.dailyLogVolatility())
        .isEqualTo(chain.regimeVolatility(MarketRegime.SIDEWAYS, 0.25));
    assertThat(process.logReturn(1.0, new SequenceRandom()))
        .isEqualTo(chain.regimeDrift(MarketRegime.SIDEWAYS, 0.08, 0.25));
  }

  @Test
  void splitting_keeps_the_path_random_to_switch_regimes() {
    SequenceRandom random = new SequenceRandom(0.7, 0.0);
    RegimeSwitchingProcess process =
        RegimeSwitchingProcess.splitting(chain, 0.08, 0.25, ScriptedRegimeProcess::new, random);

    process.endSession();

    assertThatThrownBy(random::nextDouble).isInstanceOf(IllegalStateException.class);
  }

  @Test
  void splitting_without_volatility_gives_every_regime_the_drift_and_zero_volatility() {
    List<double[]> calls = new ArrayList<>();

    RegimeSwitchingProcess.splitting(
        chain,
        0.08,
        0.0,
        (drift, volatility) -> {
          calls.add(new double[] {drift, volatility});
          return new ScriptedRegimeProcess(drift, volatility);
        },
        new SequenceRandom(0.7));

    assertThat(calls).hasSize(MarketRegime.values().length);
    assertThat(calls).allSatisfy(call -> assertThat(call).containsExactly(0.08, 0.0));
  }

  @Test
  void brownian_regime_path_repeats_the_returns_recorded_before_the_refactor() {
    GeometricBrownianMotionModel model = new GeometricBrownianMotionModel();
    SeededRandomProvider random = new SeededRandomProvider(42);
    PriceProcess path =
        model.startPath(StrategyParameters.resolve(model.descriptor(), Map.of()), chain, random);
    double[] returns = new double[300];
    for (int i = 0; i < returns.length; i++) {
      returns[i] = path.logReturn(0.35, random) + path.logReturn(0.65, random);
      path.endSession();
    }

    assertThat(returns[0]).isEqualTo(-0.029961904849234607);
    assertThat(returns[1]).isEqualTo(-0.007767438975582416);
    assertThat(returns[2]).isEqualTo(0.005792534355665254);
    assertThat(returns[299]).isEqualTo(0.020450220226519312);
    assertThat(Arrays.stream(returns).sum()).isEqualTo(-0.5001383431060332);
  }

  private double[] trace() {
    SeededRandomProvider random = new SeededRandomProvider(42);
    RegimeSwitchingProcess process = new RegimeSwitchingProcess(chain, processes(), random);
    double[] out = new double[SESSIONS * 3];
    for (int i = 0; i < SESSIONS; i++) {
      out[3 * i] = process.dailyLogVolatility();
      out[3 * i + 1] = process.logReturn(0.35, random);
      out[3 * i + 2] = process.logReturn(0.65, random);
      process.endSession();
    }
    return out;
  }
}
