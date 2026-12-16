package com.simulator.domain.calibration;

import static org.assertj.core.api.Assertions.assertThat;

import com.simulator.domain.model.Candle;
import com.simulator.domain.option.EquitySurfaceProfile;
import com.simulator.domain.option.ImpliedVolatilitySurface;
import com.simulator.domain.option.ImpliedVolatilitySurfaces;
import com.simulator.domain.option.OptionType;
import com.simulator.domain.rates.RateCurve;
import com.simulator.support.TestMarketSnapshots;
import com.simulator.support.TestOptionSeries;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class SurfaceComparisonTest {

  private static final int SESSION = 300;
  private static final double MARKET_VOLATILITY = 0.27;
  private static final RateCurve CURVE = RateCurve.flat(0.04);
  private static final ContractScreen SCREEN = new ContractScreen(0.25);
  private static final ImpliedVolatilitySurfaces SURFACES =
      new ImpliedVolatilitySurfaces(EquitySurfaceProfile.standard());
  private static final List<Candle> CANDLES = TestOptionSeries.constantMagnitude(0.2, 400, 7L);

  private static PreparedSnapshot prepared(
      List<Candle> candles, int session, Double snapshotDividend, double defaultDividend) {
    Candle candle = candles.get(session);
    return preparedAt(candle.date(), candle.close(), snapshotDividend, defaultDividend);
  }

  // Añade un contrato vencido y otro a precio cero para que el lado de mercado traiga exclusiones.
  private static PreparedSnapshot preparedAt(
      LocalDate date, double spot, Double snapshotDividend, double defaultDividend) {
    MarketSnapshot snapshot =
        TestMarketSnapshots.priced(
            "TEST",
            spot,
            date,
            (strike, expiry) -> MARKET_VOLATILITY,
            CURVE,
            0.01,
            snapshotDividend);
    snapshot =
        TestMarketSnapshots.withContracts(
            snapshot,
            new MarketOptionQuote(OptionType.CALL, spot, date.minusDays(3), 1.0, 1.1),
            new MarketOptionQuote(OptionType.PUT, spot, date.plusDays(30), 0.0, 0.0));
    return MarketQuotes.prepare(snapshot, CURVE, defaultDividend, SCREEN);
  }

  private static PreparedSnapshot prepared(Double snapshotDividend, double defaultDividend) {
    return prepared(CANDLES, SESSION, snapshotDividend, defaultDividend);
  }

  private static SnapshotComparison compare(PreparedSnapshot prepared, List<Candle> candles) {
    return SurfaceComparison.compare(prepared, candles, SURFACES);
  }

  @Test
  void engine_volatility_is_the_surface_volatility() {
    PreparedSnapshot prepared = prepared(0.01, 0);
    ImpliedVolatilitySurface surface = SURFACES.at(CANDLES, SESSION, List.of());

    SnapshotComparison comparison = compare(prepared, CANDLES);

    assertThat(comparison.status()).isEqualTo(SnapshotStatus.COMPARED);
    assertThat(comparison.contracts()).hasSameSizeAs(prepared.contracts()).isNotEmpty();
    for (int i = 0; i < prepared.contracts().size(); i++) {
      PreparedContract contract = prepared.contracts().get(i);
      ContractComparison compared = comparison.contracts().get(i);
      double expected =
          surface.volatility(prepared.spot(), contract.strike(), contract.expiry(), 0);
      assertThat(compared.contract()).isEqualTo(contract);
      assertThat(compared.engineVolatility()).isEqualTo(expected);
      assertThat(compared.difference()).isEqualTo(expected - contract.marketVolatility());
    }
  }

  @Test
  void comparison_carries_symbol_date_and_market_exclusions() {
    PreparedSnapshot prepared = prepared(0.01, 0);

    SnapshotComparison comparison = compare(prepared, CANDLES);

    assertThat(comparison.symbol()).isEqualTo(prepared.symbol());
    assertThat(comparison.date()).isEqualTo(prepared.date());
    assertThat(comparison.exclusions()).isEqualTo(prepared.exclusions());
    assertThat(comparison.exclusions().get(ExclusionReason.EXPIRED)).isEqualTo(1);
    assertThat(comparison.exclusions().get(ExclusionReason.ZERO_PRICE)).isEqualTo(1);
  }

  @ParameterizedTest
  @ValueSource(booleans = {true, false})
  void ignores_candles_after_the_snapshot_date(boolean truncate) {
    PreparedSnapshot prepared = prepared(0.01, 0);
    List<Candle> other = TestOptionSeries.withDifferentFuture(CANDLES, SESSION, truncate);

    assertThat(compare(prepared, other)).isEqualTo(compare(prepared, CANDLES));
  }

  @Test
  void snapshot_date_without_a_candle() {
    LocalDate date = CANDLES.get(SESSION).date();
    int toSaturday = (DayOfWeek.SATURDAY.getValue() - date.getDayOfWeek().getValue() + 7) % 7;
    PreparedSnapshot prepared = preparedAt(date.plusDays(toSaturday), 100, 0.013, 0);

    for (List<Candle> candles : List.of(CANDLES, List.<Candle>of())) {
      SnapshotComparison comparison = compare(prepared, candles);

      assertThat(comparison.status()).isEqualTo(SnapshotStatus.NO_CANDLE_AT_DATE);
      assertThat(comparison.contracts()).isEmpty();
      assertThat(comparison.exclusions()).isEqualTo(prepared.exclusions());
      assertThat(comparison.exclusions().get(ExclusionReason.EXPIRED)).isEqualTo(1);
    }
  }

  @Test
  void insufficient_history() {
    SnapshotComparison short_ = compare(prepared(CANDLES, 251, 0.01, 0), CANDLES);

    assertThat(short_.status()).isEqualTo(SnapshotStatus.INSUFFICIENT_HISTORY);
    assertThat(short_.contracts()).isEmpty();
    assertThat(short_.exclusions().get(ExclusionReason.EXPIRED)).isEqualTo(1);
    assertThat(compare(prepared(CANDLES, 252, 0.01, 0), CANDLES).status())
        .isEqualTo(SnapshotStatus.COMPARED);
  }

  @Test
  void profile_changes_the_engine_side_only() {
    PreparedSnapshot prepared = prepared(0.01, 0);
    ImpliedVolatilitySurfaces other =
        new ImpliedVolatilitySurfaces(new EquitySurfaceProfile(0.06, 5.0, 0.0, 0.30, 0.0));

    SnapshotComparison base = compare(prepared, CANDLES);
    SnapshotComparison changed = SurfaceComparison.compare(prepared, CANDLES, other);

    assertThat(changed.contracts())
        .extracting(ContractComparison::contract)
        .isEqualTo(base.contracts().stream().map(ContractComparison::contract).toList());
    for (int i = 0; i < base.contracts().size(); i++) {
      assertThat(changed.contracts().get(i).engineVolatility())
          .isNotEqualTo(base.contracts().get(i).engineVolatility());
    }
  }

  @Test
  void carries_the_dividend_of_the_snapshot() {
    ImpliedVolatilitySurfaces profileWithDividend =
        new ImpliedVolatilitySurfaces(new EquitySurfaceProfile(0.02, 5.0, 0.0, 0.30, 0.05));
    PreparedSnapshot market = prepared(0.013, 0);
    PreparedSnapshot defaulted = prepared(null, 0.007);

    SnapshotComparison fromMarket = SurfaceComparison.compare(market, CANDLES, profileWithDividend);
    SnapshotComparison fromDefault = compare(defaulted, CANDLES);

    assertThat(fromMarket.dividendYield()).isEqualTo(market.dividendYield());
    assertThat(fromMarket.marketDividend()).isTrue();
    assertThat(fromDefault.dividendYield()).isEqualTo(defaulted.dividendYield());
    assertThat(fromDefault.marketDividend()).isFalse();
  }

  @Test
  void carries_the_dividend_without_a_candle() {
    LocalDate date = LocalDate.of(2026, 1, 3);
    PreparedSnapshot market = preparedAt(date, 100, 0.013, 0);
    PreparedSnapshot defaulted = preparedAt(date, 100, null, 0.007);

    SnapshotComparison fromMarket = compare(market, List.of());
    SnapshotComparison fromDefault = compare(defaulted, List.of());

    assertThat(fromMarket.status()).isEqualTo(SnapshotStatus.NO_CANDLE_AT_DATE);
    assertThat(fromMarket.dividendYield()).isEqualTo(market.dividendYield());
    assertThat(fromMarket.marketDividend()).isTrue();
    assertThat(fromDefault.dividendYield()).isEqualTo(defaulted.dividendYield());
    assertThat(fromDefault.marketDividend()).isFalse();
  }

  @Test
  void same_inputs_same_comparison() {
    assertThat(compare(prepared(0.01, 0), CANDLES))
        .isEqualTo(compare(prepared(0.01, 0), TestOptionSeries.constantMagnitude(0.2, 400, 7L)));
  }
}
