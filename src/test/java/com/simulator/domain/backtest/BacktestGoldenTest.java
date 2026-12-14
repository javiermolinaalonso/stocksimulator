package com.simulator.domain.backtest;

import static org.assertj.core.api.Assertions.assertThat;

import com.simulator.domain.model.Candle;
import com.simulator.support.ScriptedStrategy;
import com.simulator.support.TestCandles;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;

// Caracterización de CA-6: valores capturados del motor de main antes de extraer Portfolio.
// Pasa antes y después del refactor a propósito; no debe cambiarse para dar verde.
class BacktestGoldenTest {

  private static final int DAYS = 504;
  private static final double CAPITAL = 10_000.0;
  private static final double COMMISSION = 0.1;

  private static final List<List<Candle>> PATHS = TestCandles.simulated(3, DAYS);

  private record Golden(
      double finalCapital,
      double totalReturn,
      double dcaReturn,
      double maxDrawdown,
      int tradeCount,
      int winningTrades,
      List<Trade> trades) {}

  private static final List<Golden> GOLDEN =
      List.of(
          new Golden(
              9756.210743680846,
              -0.02437892563191546,
              0.06986819746738782,
              0.3818837921137451,
              3,
              2,
              List.of(
                  trade(
                      "2026-02-03",
                      89.69510288829966,
                      "2026-06-23",
                      94.84549095174091,
                      111.37742940605006,
                      10000.0,
                      10553.083325986723,
                      false),
                  trade(
                      "2026-10-13",
                      109.69938470016031,
                      "2027-05-11",
                      89.02583570757821,
                      96.10391903306743,
                      10553.083325986723,
                      8547.175974985566,
                      false),
                  trade(
                      "2027-07-20",
                      92.35216034779526,
                      "2027-12-09",
                      105.6268128473734,
                      92.45736434850778,
                      8547.175974985566,
                      9756.210743680846,
                      true))),
          new Golden(
              10339.573313234585,
              0.03395733132345846,
              -0.06399689644492645,
              0.1922293603856692,
              3,
              2,
              List.of(
                  trade(
                      "2026-02-03",
                      110.23531333477375,
                      "2026-06-23",
                      117.60848996144297,
                      90.6244078036166,
                      10000.0,
                      10647.541555677924,
                      false),
                  trade(
                      "2026-10-13",
                      109.320220384891,
                      "2027-05-11",
                      113.92787321874484,
                      97.30043182841051,
                      10647.541555677924,
                      11074.1460302148,
                      false),
                  trade(
                      "2027-07-20",
                      100.47863764541,
                      "2027-12-09",
                      94.00148145793665,
                      110.1038310880493,
                      11074.1460302148,
                      10339.573313234585,
                      true))),
          new Golden(
              10668.10063479148,
              0.06681006347914797,
              0.10707767546617841,
              0.25887402138441623,
              3,
              1,
              List.of(
                  trade(
                      "2026-02-03",
                      90.72592826777101,
                      "2026-06-23",
                      102.62492901144228,
                      110.11196226645596,
                      10000.0,
                      11288.93207859475,
                      false),
                  trade(
                      "2026-10-13",
                      113.40219449853991,
                      "2027-05-11",
                      110.40925048681376,
                      99.4482908733815,
                      11288.93207859475,
                      10969.031246267168,
                      false),
                  trade(
                      "2027-07-20",
                      113.28397579815544,
                      "2027-12-09",
                      110.39665182041688,
                      96.73100803434639,
                      10969.031246267168,
                      10668.10063479148,
                      true))));

  private final BacktestEngine engine = new BacktestEngine();

  private static Trade trade(
      String entryDate,
      double entryPrice,
      String exitDate,
      double exitPrice,
      double shares,
      double entryCapital,
      double exitCapital,
      boolean closedAtEnd) {
    return new Trade(
        LocalDate.parse(entryDate),
        entryPrice,
        LocalDate.parse(exitDate),
        exitPrice,
        shares,
        entryCapital,
        exitCapital,
        closedAtEnd);
  }

  private static ScriptedStrategy script() {
    char[] signals = new char[DAYS];
    Arrays.fill(signals, '.');
    signals[20] = 'B';
    signals[120] = 'S';
    signals[200] = 'B';
    signals[350] = 'S';
    signals[400] = 'B';
    return ScriptedStrategy.of(new String(signals));
  }

  private BacktestResult run(List<Candle> candles, BacktestSettings settings) {
    return engine.run(candles, script(), ScriptedStrategy.PARAMETERS, settings);
  }

  @Test
  void matches_the_golden_values_of_main() {
    assertThat(PATHS).hasSameSizeAs(GOLDEN);
    for (int i = 0; i < GOLDEN.size(); i++) {
      Golden golden = GOLDEN.get(i);
      BacktestResult result = run(PATHS.get(i), new BacktestSettings(CAPITAL, COMMISSION));
      BacktestMetrics metrics = result.metrics();

      assertThat(metrics.finalCapital()).isEqualTo(golden.finalCapital());
      assertThat(metrics.totalReturn()).isEqualTo(golden.totalReturn());
      assertThat(metrics.dcaReturn()).isEqualTo(golden.dcaReturn());
      assertThat(metrics.maxDrawdown()).isEqualTo(golden.maxDrawdown());
      assertThat(metrics.tradeCount()).isEqualTo(golden.tradeCount());
      assertThat(metrics.winningTrades()).isEqualTo(golden.winningTrades());
      assertThat(result.trades()).isEqualTo(golden.trades());
    }
  }

  @Test
  void contribution_metrics_without_contributions_match_the_golden() {
    for (List<Candle> candles : PATHS) {
      BacktestMetrics metrics = run(candles, new BacktestSettings(CAPITAL, COMMISSION)).metrics();

      assertThat(metrics.contributedCapital()).isEqualTo(10_000.0);
      // El guion termina con posición abierta: no queda efectivo antes del cierre forzoso.
      assertThat(metrics.uninvestedCash()).isZero();
    }
  }

  // Valores capturados con el Portfolio de posición única, antes de repartirlo en lotes: la cuenta
  // no debe cambiar ni un bit. No se asierta nada de trades(), que es lo que cambia.
  private record ContributionGolden(
      double finalCapital,
      double totalReturn,
      double maxDrawdown,
      double uninvestedCash,
      double contributedCapital,
      double dcaFinalCapital,
      double equitySum) {}

  private static final List<ContributionGolden> CONTRIBUTION_GOLDEN =
      List.of(
          new ContributionGolden(
              12437.556496701243,
              0.03646304139177037,
              0.38242233122888225,
              1500.0,
              12000.0,
              13161.354951572255,
              2957347.1700506187),
          new ContributionGolden(
              11476.302137761366,
              -0.04364148851988614,
              0.19487496920044795,
              1500.0,
              12000.0,
              10532.536491013749,
              3061516.0465873578),
          new ContributionGolden(
              12657.301525058281,
              0.05477512708818999,
              0.24981064734551656,
              1500.0,
              12000.0,
              13008.10580192228,
              3270522.344012058));

  private static ScriptedStrategy repeatedBuysScript() {
    char[] signals = new char[DAYS];
    Arrays.fill(signals, '.');
    for (int i = 20; i <= 340; i += 20) {
      signals[i] = 'B';
    }
    signals[350] = 'S';
    for (int i = 400; i <= 440; i += 20) {
      signals[i] = 'B';
    }
    return ScriptedStrategy.of(new String(signals));
  }

  @Test
  void contributions_with_repeated_buys_keep_the_account_of_main() {
    assertThat(PATHS).hasSameSizeAs(CONTRIBUTION_GOLDEN);
    for (int i = 0; i < CONTRIBUTION_GOLDEN.size(); i++) {
      ContributionGolden golden = CONTRIBUTION_GOLDEN.get(i);
      BacktestResult result =
          engine.run(
              PATHS.get(i),
              repeatedBuysScript(),
              ScriptedStrategy.PARAMETERS,
              new BacktestSettings(0.0, COMMISSION, 500.0));
      BacktestMetrics metrics = result.metrics();
      double equitySum = 0.0;
      for (double equity : result.equity().strategy()) {
        equitySum += equity;
      }

      assertThat(metrics.finalCapital()).isEqualTo(golden.finalCapital());
      assertThat(metrics.totalReturn()).isEqualTo(golden.totalReturn());
      assertThat(metrics.maxDrawdown()).isEqualTo(golden.maxDrawdown());
      assertThat(metrics.uninvestedCash()).isEqualTo(golden.uninvestedCash());
      assertThat(metrics.contributedCapital()).isEqualTo(golden.contributedCapital());
      assertThat(metrics.dcaFinalCapital()).isEqualTo(golden.dcaFinalCapital());
      assertThat(equitySum).isEqualTo(golden.equitySum());
    }
  }

  @Test
  void explicit_zero_contribution_matches_the_golden() {
    for (List<Candle> candles : PATHS) {
      assertThat(run(candles, new BacktestSettings(CAPITAL, COMMISSION, 0.0)))
          .isEqualTo(run(candles, new BacktestSettings(CAPITAL, COMMISSION)));
    }
  }
}
