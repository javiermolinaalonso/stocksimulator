package com.simulator.domain.strategy.weekday;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.assertj.core.api.Assertions.within;

import com.simulator.domain.backtest.BacktestEngine;
import com.simulator.domain.backtest.BacktestResult;
import com.simulator.domain.backtest.BacktestSettings;
import com.simulator.domain.backtest.Contribution;
import com.simulator.domain.backtest.Trade;
import com.simulator.domain.model.Candle;
import com.simulator.domain.strategy.ChoiceParameter;
import com.simulator.domain.strategy.InvalidStrategyParameterException;
import com.simulator.domain.strategy.Signal;
import com.simulator.domain.strategy.SignalExecution;
import com.simulator.domain.strategy.StrategyDescriptor;
import com.simulator.domain.strategy.StrategyParameters;
import com.simulator.domain.strategy.StrategySignals;
import com.simulator.support.ScriptedStrategy;
import com.simulator.support.TestCandles;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class WeekdayStrategyTest {

  private static final List<String> DAYS =
      List.of("Lunes", "Martes", "Miércoles", "Jueves", "Viernes");
  private static final double CAPITAL = 1000.0;
  private static final double CONTRIBUTION = 500.0;
  // Solo absorbe el redondeo de unas pocas multiplicaciones y divisiones en double.
  private static final double TOLERANCE = 1e-9;
  private static final double[] TWO_WEEK_CLOSES = {
    100, 101, 102, 103, 104, 110, 111, 112, 113, 121
  };

  private final WeekdayStrategy strategy = new WeekdayStrategy();

  @Test
  void describes_weekday_strategy_with_buy_and_sell_days() {
    StrategyDescriptor descriptor = strategy.descriptor();

    assertThat(descriptor.id()).isEqualTo("weekday");
    assertThat(descriptor.name()).isEqualTo("Día de la semana");
    assertThat(descriptor.parameters())
        .containsExactly(
            new ChoiceParameter("buyDay", "Día de compra", "Lunes", DAYS),
            new ChoiceParameter("sellDay", "Día de venta", "Viernes", DAYS));
  }

  @Test
  void executes_at_the_same_close() {
    List<Candle> candles = flatOn(january(5, 16));

    StrategySignals evaluation = strategy.evaluate(candles, parameters("Lunes", "Viernes"));

    assertThat(strategy.execution()).isEqualTo(SignalExecution.SAME_CLOSE);
    assertThat(evaluation.indicators()).isEmpty();
    assertThat(evaluation.signals()).hasSameSizeAs(candles);
  }

  @ParameterizedTest
  @CsvSource({
    "Lunes, Viernes, B...SB...S",
    "Viernes, Lunes, ....BS....",
    "Miércoles, Martes, BSB...SB.."
  })
  void signals_follow_the_weekdays(String buyDay, String sellDay, String expected) {
    assertSignals(january(5, 16), buyDay, sellDay, expected);
  }

  @ParameterizedTest
  @CsvSource({
    "9, Lunes, Viernes, B..SB...SB...S",
    "9, Viernes, Lunes, ........BS....",
    "12, Lunes, Viernes, B...SB..SB...S",
    "12, Viernes, Lunes, ........BS....",
    "8 9, Lunes, Viernes, B.SB...SB...S",
    "8 9, Viernes, Lunes, .......BS....",
    "12 13 14 15, Lunes, Viernes, B...S.B...S",
    "12 13 14 15, Viernes, Lunes, .....BS...."
  })
  void missing_sessions_move_the_orders(
      String missing, String buyDay, String sellDay, String expected) {
    List<Integer> holidays = Arrays.stream(missing.split(" ")).map(Integer::valueOf).toList();
    List<LocalDate> dates =
        january(5, 23).stream().filter(date -> !holidays.contains(date.getDayOfMonth())).toList();

    assertSignals(dates, buyDay, sellDay, expected);
  }

  @Test
  void last_session_never_opens_a_position() {
    assertSignals(january(5, 19), "Lunes", "Viernes", "B...SB...S.");
  }

  @Test
  void series_ending_mid_week_leaves_the_position_open() {
    List<LocalDate> dates = january(5, 21);
    List<Candle> candles = flatOn(dates);

    assertSignals(dates, "Lunes", "Viernes", "B...SB...SB..");
    Trade last = run(candles, "Lunes", "Viernes", free()).trades().getLast();

    assertThat(last.entryDate()).isEqualTo(day(19));
    assertThat(last.exitDate()).isEqualTo(day(21));
    assertThat(last.exitPrice()).isEqualTo(candles.getLast().close());
    assertThat(last.closedAtEnd()).isTrue();
  }

  @Test
  void series_starting_mid_week_buys_on_its_first_session() {
    assertSignals(january(7, 16), "Lunes", "Viernes", "B.SB...S");
  }

  @Test
  void single_session_does_not_trade() {
    assertSignals(january(5, 5), "Lunes", "Viernes", ".");
  }

  @ParameterizedTest
  @CsvSource({"0.0, 1.0", "0.1, 0.999"})
  void buys_monday_close_and_sells_friday_close(double commission, double sideFactor) {
    BacktestResult result =
        run(twoWeeks(), "Lunes", "Viernes", new BacktestSettings(CAPITAL, commission));

    assertThat(result.trades())
        .extracting(
            Trade::entryDate,
            Trade::entryPrice,
            Trade::exitDate,
            Trade::exitPrice,
            Trade::closedAtEnd)
        .containsExactly(
            tuple(day(5), 100.0, day(9), 104.0, false),
            tuple(day(12), 110.0, day(16), 121.0, false));
    // Dos operaciones completas: cada una vende a (1 - c) y compra a (1 + c).
    double roundTrip = sideFactor / (2.0 - sideFactor);
    assertThat(result.metrics().finalCapital())
        .isCloseTo(1144.0 * roundTrip * roundTrip, within(TOLERANCE));
  }

  @Test
  void is_only_invested_over_the_weekend() {
    BacktestResult result = run(twoWeeks(), "Viernes", "Lunes", free());

    assertThat(result.trades())
        .extracting(
            Trade::entryDate,
            Trade::entryPrice,
            Trade::exitDate,
            Trade::exitPrice,
            Trade::closedAtEnd)
        .containsExactly(tuple(day(9), 104.0, day(12), 110.0, false));
    double sold = CAPITAL * 110 / 104;
    assertThat(result.metrics().finalCapital()).isCloseTo(sold, within(TOLERANCE));
    List<Double> equity = result.equity().strategy();
    assertThat(equity.subList(0, 5))
        .allSatisfy(value -> assertThat(value).isCloseTo(CAPITAL, within(TOLERANCE)));
    assertThat(equity.subList(5, 10))
        .allSatisfy(value -> assertThat(value).isCloseTo(sold, within(TOLERANCE)));
  }

  // La serie va del lunes 26 de enero al viernes 6 de febrero: el abono de febrero entra el lunes
  // 2.
  @ParameterizedTest
  @CsvSource({"Lunes, 100, 2026-02-02, 110", "Miércoles, 102, 2026-02-04, 112"})
  void contributions_wait_for_the_next_buy(
      String buyDay, double firstEntry, LocalDate secondDate, double secondEntry) {
    List<LocalDate> dates = weekdays(day(26), LocalDate.of(2026, 2, 6));
    List<Candle> candles = TestCandles.dated(dates, openOneBelow(TWO_WEEK_CLOSES));

    BacktestResult result =
        run(candles, buyDay, "Viernes", new BacktestSettings(CAPITAL, 0.0, CONTRIBUTION));

    assertThat(result.contributions())
        .containsExactly(
            new Contribution(day(26), CAPITAL + CONTRIBUTION),
            new Contribution(LocalDate.of(2026, 2, 2), CONTRIBUTION));
    assertThat(result.trades()).hasSize(2);
    Trade second = result.trades().getLast();
    assertThat(second.entryDate()).isEqualTo(secondDate);
    assertThat(second.entryPrice()).isEqualTo(secondEntry);
    double firstExit = (CAPITAL + CONTRIBUTION) * 104 / firstEntry;
    assertThat(second.entryCapital()).isCloseTo(firstExit + CONTRIBUTION, within(TOLERANCE));
  }

  @ParameterizedTest
  @ValueSource(strings = {"Lunes", "Martes", "Miércoles", "Jueves", "Viernes"})
  void same_buy_and_sell_day_is_rejected(String weekday) {
    List<Candle> candles = twoWeeks();
    StrategyParameters parameters = parameters(weekday, weekday);

    assertThatThrownBy(() -> strategy.evaluate(candles, parameters))
        .isInstanceOfSatisfying(
            InvalidStrategyParameterException.class,
            e -> assertThat(e.parameter()).isEqualTo("sellDay"))
        .hasMessage("El día de venta debe ser distinto del de compra");
  }

  @ParameterizedTest
  @CsvSource({"Lunes, Viernes", "Viernes, Lunes", "Miércoles, Martes"})
  void later_prices_do_not_change_past_trades(String buyDay, String sellDay) {
    List<Candle> candles = TestCandles.simulated(1, 60).getFirst();
    StrategyParameters parameters = parameters(buyDay, sellDay);
    List<Signal> signals = strategy.evaluate(candles, parameters).signals();
    List<Trade> trades = run(candles, buyDay, sellDay, free()).trades();

    for (int k = 0; k < candles.size(); k++) {
      List<Candle> changed = raisedAfter(candles, k);
      LocalDate cut = candles.get(k).date();
      List<Trade> changedTrades = run(changed, buyDay, sellDay, free()).trades();

      assertThat(strategy.evaluate(changed, parameters).signals()).isEqualTo(signals);
      assertThat(closedBy(changedTrades, cut)).isEqualTo(closedBy(trades, cut));
      assertThat(entriesOpenAt(changedTrades, cut)).isEqualTo(entriesOpenAt(trades, cut));
    }
  }

  @Test
  void is_deterministic() {
    List<Candle> first = TestCandles.simulated(1, 252).getFirst();
    List<Candle> second = TestCandles.simulated(1, 252).getFirst();
    StrategyParameters parameters = parameters("Lunes", "Viernes");

    assertThat(strategy.evaluate(second, parameters))
        .isEqualTo(strategy.evaluate(first, parameters));
    assertThat(run(second, "Lunes", "Viernes", free()))
        .isEqualTo(run(first, "Lunes", "Viernes", free()));
  }

  @Test
  void orders_alternate_starting_with_a_buy_for_every_pair_of_days() {
    List<List<Candle>> paths = TestCandles.simulated(3, 504);

    for (String buyDay : DAYS) {
      for (String sellDay : DAYS.stream().filter(d -> !d.equals(buyDay)).toList()) {
        for (List<Candle> candles : paths) {
          List<Signal> orders =
              strategy.evaluate(candles, parameters(buyDay, sellDay)).signals().stream()
                  .filter(signal -> signal != Signal.NONE)
                  .toList();

          assertThat(orders).as("%s -> %s", buyDay, sellDay).isNotEmpty();
          for (int i = 0; i < orders.size(); i++) {
            assertThat(orders.get(i))
                .as("%s -> %s, order %d", buyDay, sellDay, i)
                .isEqualTo(i % 2 == 0 ? Signal.BUY : Signal.SELL);
          }
        }
      }
    }
  }

  private void assertSignals(
      List<LocalDate> dates, String buyDay, String sellDay, String expected) {
    assertThat(strategy.evaluate(flatOn(dates), parameters(buyDay, sellDay)).signals())
        .isEqualTo(ScriptedStrategy.signals(expected));
  }

  private StrategyParameters parameters(String buyDay, String sellDay) {
    return StrategyParameters.resolve(
        strategy.descriptor(), Map.of("buyDay", buyDay, "sellDay", sellDay));
  }

  private BacktestResult run(
      List<Candle> candles, String buyDay, String sellDay, BacktestSettings settings) {
    return new BacktestEngine().run(candles, strategy, parameters(buyDay, sellDay), settings);
  }

  private static BacktestSettings free() {
    return new BacktestSettings(CAPITAL, 0.0);
  }

  private static LocalDate day(int dayOfJanuary) {
    return LocalDate.of(2026, 1, dayOfJanuary);
  }

  private static List<LocalDate> january(int from, int to) {
    return weekdays(day(from), day(to));
  }

  private static List<LocalDate> weekdays(LocalDate from, LocalDate to) {
    return from.datesUntil(to.plusDays(1))
        .filter(date -> date.getDayOfWeek().compareTo(DayOfWeek.FRIDAY) <= 0)
        .toList();
  }

  private static List<Candle> flatOn(List<LocalDate> dates) {
    return TestCandles.onDates(100.0, dates.toArray(LocalDate[]::new));
  }

  private static List<Candle> twoWeeks() {
    return TestCandles.dated(january(5, 16), openOneBelow(TWO_WEEK_CLOSES));
  }

  private static double[][] openOneBelow(double[] closes) {
    return Arrays.stream(closes)
        .mapToObj(close -> new double[] {close - 1, close})
        .toArray(double[][]::new);
  }

  private static List<Candle> raisedAfter(List<Candle> candles, int cut) {
    List<Candle> changed = new ArrayList<>(candles.subList(0, cut + 1));
    for (Candle c : candles.subList(cut + 1, candles.size())) {
      changed.add(
          new Candle(
              c.date(),
              c.open() * 1.5,
              c.high() * 1.5,
              c.low() * 1.5,
              c.close() * 1.5,
              c.volume()));
    }
    return changed;
  }

  private static List<Trade> closedBy(List<Trade> trades, LocalDate cut) {
    return trades.stream().filter(trade -> !trade.exitDate().isAfter(cut)).toList();
  }

  private static List<List<Object>> entriesOpenAt(List<Trade> trades, LocalDate cut) {
    return trades.stream()
        .filter(trade -> !trade.entryDate().isAfter(cut) && trade.exitDate().isAfter(cut))
        .map(trade -> List.<Object>of(trade.entryDate(), trade.entryPrice()))
        .toList();
  }
}
