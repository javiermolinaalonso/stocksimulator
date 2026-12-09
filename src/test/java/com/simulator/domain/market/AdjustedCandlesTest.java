package com.simulator.domain.market;

import static com.simulator.support.TestMarketData.AAPL_CANDLES;
import static com.simulator.support.TestMarketData.AAPL_SESSIONS;
import static com.simulator.support.TestMarketData.FROM;
import static com.simulator.support.TestMarketData.TO;
import static com.simulator.support.TestMarketData.session;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;
import static org.junit.jupiter.params.provider.Arguments.argumentSet;

import com.simulator.domain.engine.SeededRandomProvider;
import com.simulator.domain.model.Candle;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

class AdjustedCandlesTest {

  private static final LocalDate JAN_2 = LocalDate.of(2025, 1, 2);
  private static final LocalDate JAN_3 = LocalDate.of(2025, 1, 3);
  private static final LocalDate JAN_7 = LocalDate.of(2025, 1, 7);

  // El producto en coma flotante por 98.98 / 101 no es exacto; 1e-9 deja margen de sobra sobre
  // el error de redondeo (~1e-14 a escala 100) y sigue detectando cualquier factor equivocado.
  private static final double FLOATING_POINT_TOLERANCE = 1e-9;

  @Test
  void adjusts_open_high_low_close_by_adjusted_close_over_close() {
    assertThat(AdjustedCandles.of(AAPL_SESSIONS, FROM, TO)).isEqualTo(AAPL_CANDLES);
  }

  @Test
  void keeps_traded_volume_unadjusted() {
    List<Candle> candles = AdjustedCandles.of(AAPL_SESSIONS, FROM, TO);

    assertThat(candles).extracting(Candle::volume).startsWith(1000L, 2000L);
  }

  @ParameterizedTest
  @MethodSource("sessionsWithOneMissingValue")
  void drops_sessions_with_missing_values(MarketSession incomplete) {
    assertThat(AdjustedCandles.of(List.of(incomplete), FROM, TO)).isEmpty();
  }

  static Stream<Arguments> sessionsWithOneMissingValue() {
    return Stream.of(
        argumentSet("open", session(FROM, null, 11.0, 9.0, 10.0, 10.0, 100L)),
        argumentSet("high", session(FROM, 10.0, null, 9.0, 10.0, 10.0, 100L)),
        argumentSet("low", session(FROM, 10.0, 11.0, null, 10.0, 10.0, 100L)),
        argumentSet("close", session(FROM, 10.0, 11.0, 9.0, null, 10.0, 100L)),
        argumentSet("adjustedClose", session(FROM, 10.0, 11.0, 9.0, 10.0, null, 100L)),
        argumentSet("volume", session(FROM, 10.0, 11.0, 9.0, 10.0, 10.0, null)));
  }

  @ParameterizedTest
  @MethodSource("sessionsWithOneInvalidValue")
  void drops_sessions_with_invalid_values(MarketSession invalid) {
    assertThat(AdjustedCandles.of(List.of(invalid), FROM, TO)).isEmpty();
  }

  static Stream<Arguments> sessionsWithOneInvalidValue() {
    return Stream.of(
        argumentSet("close 0", session(FROM, 10.0, 11.0, 9.0, 0.0, 10.0, 100L)),
        argumentSet("close -1", session(FROM, 10.0, 11.0, 9.0, -1.0, 10.0, 100L)),
        argumentSet("close NaN", session(FROM, 10.0, 11.0, 9.0, Double.NaN, 10.0, 100L)),
        argumentSet(
            "close Infinity", session(FROM, 10.0, 11.0, 9.0, Double.POSITIVE_INFINITY, 10.0, 100L)),
        argumentSet("adjustedClose 0", session(FROM, 10.0, 11.0, 9.0, 10.0, 0.0, 100L)),
        argumentSet("volume -1", session(FROM, 10.0, 11.0, 9.0, 10.0, 10.0, -1L)));
  }

  @Test
  void widens_high_and_low_to_keep_the_candle_invariant() {
    List<Candle> candles =
        AdjustedCandles.of(List.of(session(FROM, 10.0, 9.0, 11.0, 10.5, 10.5, 100L)), FROM, TO);

    assertThat(candles).containsExactly(new Candle(FROM, 10.0, 10.5, 10.0, 10.5, 100L));
  }

  @Test
  void widens_high_to_the_close_in_the_split_fixture() {
    Candle jan7 = AdjustedCandles.of(AAPL_SESSIONS, FROM, TO).get(2);

    assertThat(jan7.date()).isEqualTo(JAN_7);
    assertThat(jan7.high()).isEqualTo(106.0);
  }

  @Test
  void adjusts_with_a_non_trivial_factor() {
    List<Candle> candles =
        AdjustedCandles.of(
            List.of(session(FROM, 100.0, 102.0, 99.0, 101.0, 98.98, 500L)), FROM, TO);

    assertThat(candles).hasSize(1);
    Candle candle = candles.getFirst();
    assertThat(candle.date()).isEqualTo(FROM);
    assertThat(candle.open()).isCloseTo(98.0, within(FLOATING_POINT_TOLERANCE));
    assertThat(candle.high()).isCloseTo(99.96, within(FLOATING_POINT_TOLERANCE));
    assertThat(candle.low()).isCloseTo(97.02, within(FLOATING_POINT_TOLERANCE));
    assertThat(candle.close()).isCloseTo(98.98, within(FLOATING_POINT_TOLERANCE));
    assertThat(candle.volume()).isEqualTo(500L);
  }

  @Test
  void keeps_only_sessions_inside_the_period_inclusive() {
    assertThat(AdjustedCandles.of(AAPL_SESSIONS, JAN_3, JAN_7))
        .containsExactly(AAPL_CANDLES.get(1), AAPL_CANDLES.get(2));
  }

  @Test
  void sorts_by_date_and_keeps_the_last_duplicate() {
    List<MarketSession> sessions =
        List.of(
            session(JAN_3, 10.0, 10.0, 10.0, 10.0, 10.0, 1L),
            session(JAN_2, 9.0, 9.0, 9.0, 9.0, 9.0, 2L),
            session(JAN_3, 11.0, 11.0, 11.0, 11.0, 11.0, 3L));

    assertThat(AdjustedCandles.of(sessions, FROM, TO))
        .containsExactly(
            new Candle(JAN_2, 9.0, 9.0, 9.0, 9.0, 2L),
            new Candle(JAN_3, 11.0, 11.0, 11.0, 11.0, 3L));
  }

  @Test
  void returns_empty_when_no_session_is_complete() {
    List<MarketSession> onlyEmpty = List.of(AAPL_SESSIONS.get(2));

    assertThat(AdjustedCandles.of(onlyEmpty, FROM, TO)).isEmpty();
  }

  @Test
  void every_candle_meets_the_invariant() {
    int count = 200;
    List<MarketSession> sessions = incoherentSessions(count, 42L);
    LocalDate to = FROM.plusDays(count - 1L);

    List<Candle> candles = AdjustedCandles.of(sessions, FROM, to);

    assertThat(candles).hasSize(count);
    assertThat(candles)
        .allSatisfy(candle -> {
          assertThat(candle.low()).isLessThanOrEqualTo(Math.min(candle.open(), candle.close()));
          assertThat(Math.min(candle.open(), candle.close()))
              .isLessThanOrEqualTo(Math.max(candle.open(), candle.close()));
          assertThat(Math.max(candle.open(), candle.close())).isLessThanOrEqualTo(candle.high());
          assertThat(candle.volume()).isGreaterThanOrEqualTo(0L);
        });
    assertThat(AdjustedCandles.of(sessions, FROM, to)).isEqualTo(candles);
  }

  @Test
  void returns_an_unmodifiable_list() {
    List<Candle> candles = AdjustedCandles.of(AAPL_SESSIONS, FROM, TO);

    assertThatThrownBy(() -> candles.add(AAPL_CANDLES.getFirst()))
        .isInstanceOf(UnsupportedOperationException.class);
  }

  @Test
  void rejects_from_after_to() {
    assertThatThrownBy(() -> AdjustedCandles.of(AAPL_SESSIONS, TO, FROM))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @ParameterizedTest
  @MethodSource("nullArguments")
  void rejects_null_arguments(List<MarketSession> sessions, LocalDate from, LocalDate to) {
    assertThatThrownBy(() -> AdjustedCandles.of(sessions, from, to))
        .isInstanceOf(NullPointerException.class);
  }

  static Stream<Arguments> nullArguments() {
    return Stream.of(
        argumentSet("sessions", null, FROM, TO),
        argumentSet("from", AAPL_SESSIONS, null, TO),
        argumentSet("to", AAPL_SESSIONS, FROM, null));
  }

  // Precios en [50, 150] sin relación entre sí (high puede quedar por debajo de low) y factor de
  // ajuste en [0.5, 1.5]: obliga a que la ampliación de high y low cubra cualquier combinación.
  private static List<MarketSession> incoherentSessions(int count, long seed) {
    SeededRandomProvider random = new SeededRandomProvider(seed);
    List<MarketSession> sessions = new ArrayList<>(count);
    for (int i = 0; i < count; i++) {
      double open = 50.0 + 100.0 * random.nextDouble();
      double high = 50.0 + 100.0 * random.nextDouble();
      double low = 50.0 + 100.0 * random.nextDouble();
      double close = 50.0 + 100.0 * random.nextDouble();
      double factor = 0.5 + random.nextDouble();
      long volume = (long) (1_000_000 * random.nextDouble());
      sessions.add(session(FROM.plusDays(i), open, high, low, close, close * factor, volume));
    }
    return List.copyOf(sessions);
  }
}
