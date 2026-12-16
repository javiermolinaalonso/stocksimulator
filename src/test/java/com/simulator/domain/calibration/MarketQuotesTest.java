package com.simulator.domain.calibration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

import com.simulator.domain.option.BlackScholes;
import com.simulator.domain.option.OptionType;
import com.simulator.domain.option.TimeToExpiry;
import com.simulator.domain.rates.RateCurve;
import com.simulator.support.TestMarketSnapshots;
import java.time.LocalDate;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import org.assertj.core.groups.Tuple;
import org.junit.jupiter.api.Test;

class MarketQuotesTest {

  private static final double SPOT = 100;
  private static final double VOLATILITY = 0.25;
  private static final double VOLATILITY_TOLERANCE = 1e-8;
  private static final LocalDate DATE = LocalDate.of(2026, 1, 5);
  private static final RateCurve CURVE =
      RateCurve.of(List.of(new RateCurve.Node(91.0 / 365, 0.043), new RateCurve.Node(5.0, 0.046)));
  private static final ContractScreen SCREEN = new ContractScreen(0.25);

  private static MarketSnapshot snapshot(double pricingDividend, Double snapshotDividend) {
    return TestMarketSnapshots.flatVolatility(VOLATILITY, CURVE, pricingDividend, snapshotDividend);
  }

  private static PreparedSnapshot prepare(MarketSnapshot snapshot, double defaultDividend) {
    return MarketQuotes.prepare(snapshot, CURVE, defaultDividend, SCREEN);
  }

  private static void assertAllRecoverVolatility(PreparedSnapshot prepared) {
    assertThat(prepared.contracts()).hasSize(40);
    assertThat(prepared.contracts())
        .allSatisfy(contract ->
            assertThat(contract.marketVolatility())
                .isCloseTo(VOLATILITY, within(VOLATILITY_TOLERANCE)));
  }

  private static PreparedContract find(
      PreparedSnapshot prepared, OptionType type, double strike, long days) {
    return prepared.contracts().stream()
        .filter(c -> c.type() == type && c.strike() == strike && c.days() == days)
        .findFirst()
        .orElseThrow();
  }

  @Test
  void recovers_the_volatility_used_to_price() {
    PreparedSnapshot prepared = prepare(snapshot(0.01, 0.01), 0);

    assertAllRecoverVolatility(prepared);
    assertThat(prepared.dividendYield()).isEqualTo(0.01);
    assertThat(prepared.marketDividend()).isTrue();
    assertThat(prepared.symbol()).isEqualTo("TEST");
    assertThat(prepared.date()).isEqualTo(DATE);
    assertThat(prepared.spot()).isEqualTo(SPOT);
  }

  @Test
  void missing_market_dividend_uses_the_default() {
    PreparedSnapshot prepared = prepare(snapshot(0.01, null), 0.01);

    assertAllRecoverVolatility(prepared);
    assertThat(prepared.dividendYield()).isEqualTo(0.01);
    assertThat(prepared.marketDividend()).isFalse();
  }

  @Test
  void market_dividend_wins_over_the_default() {
    PreparedSnapshot prepared = prepare(snapshot(0.01, 0.01), 0.03);

    assertAllRecoverVolatility(prepared);
    assertThat(prepared.dividendYield()).isEqualTo(0.01);
  }

  @Test
  void market_zero_dividend_is_not_missing() {
    PreparedSnapshot prepared = prepare(snapshot(0.0, 0.0), 0.03);

    assertAllRecoverVolatility(prepared);
    assertThat(prepared.dividendYield()).isZero();
    assertThat(prepared.marketDividend()).isTrue();
  }

  @Test
  void uses_the_rate_of_each_expiry() {
    MarketSnapshot snapshot = snapshot(0.01, 0.01);
    PreparedSnapshot withCurve = prepare(snapshot, 0);
    PreparedSnapshot flat = MarketQuotes.prepare(snapshot, RateCurve.flat(0.043), 0, SCREEN);

    for (OptionType type : OptionType.values()) {
      double curveVolatility = find(withCurve, type, SPOT, 400).marketVolatility();
      double flatVolatility = find(flat, type, SPOT, 400).marketVolatility();
      assertThat(Math.abs(curveVolatility - flatVolatility)).isGreaterThan(1e-4);
    }
  }

  @Test
  void wrong_dividend_moves_calls_and_puts_apart() {
    PreparedSnapshot prepared = prepare(snapshot(0.01, 0.0), 0);

    assertThat(prepared.contracts()).isNotEmpty();
    for (PreparedContract call : prepared.contracts()) {
      if (call.type() != OptionType.CALL) {
        continue;
      }
      PreparedContract put = find(prepared, OptionType.PUT, call.strike(), call.days());
      double callBias = call.marketVolatility() - VOLATILITY;
      double putBias = put.marketVolatility() - VOLATILITY;
      assertThat(callBias * putBias).isNegative();
    }
  }

  @Test
  void counts_exclusions_by_reason() {
    LocalDate expiry = DATE.plusDays(30);
    MarketSnapshot snapshot =
        TestMarketSnapshots.withContracts(
            snapshot(0.01, 0.01),
            new MarketOptionQuote(OptionType.CALL, 90, expiry, 0, 1),
            new MarketOptionQuote(OptionType.CALL, 91, expiry, 1, 1.5),
            new MarketOptionQuote(OptionType.CALL, 92, expiry, 1, 1.5),
            new MarketOptionQuote(OptionType.CALL, 93, expiry, 100, 100.5));

    PreparedSnapshot prepared = prepare(snapshot, 0);

    Map<ExclusionReason, Integer> expected = new EnumMap<>(ExclusionReason.class);
    for (ExclusionReason reason : ExclusionReason.values()) {
      expected.put(reason, 0);
    }
    expected.put(ExclusionReason.ZERO_PRICE, 1);
    expected.put(ExclusionReason.WIDE_SPREAD, 2);
    expected.put(ExclusionReason.ARBITRAGE_BOUNDS, 1);
    assertThat(prepared.exclusions()).isEqualTo(expected);
    assertThat(prepared.contracts()).hasSize(40);
    assertThat(prepared.contracts())
        .noneMatch(c -> c.strike() >= 90 && c.strike() <= 93 && c.days() == 30);
    assertThatThrownBy(() -> prepared.exclusions().put(ExclusionReason.CROSSED, 1))
        .isInstanceOf(UnsupportedOperationException.class);
  }

  @Test
  void unsolvable_volatility_is_excluded() {
    LocalDate expiry = DATE.plusDays(30);
    double price =
        TestMarketSnapshots.price(OptionType.CALL, SPOT, 90, DATE, expiry, 8.0, CURVE, 0.01);
    MarketSnapshot snapshot =
        TestMarketSnapshots.withContracts(
            snapshot(0.01, 0.01),
            TestMarketSnapshots.quoteAround(OptionType.CALL, 90, expiry, price));

    PreparedSnapshot prepared = prepare(snapshot, 0);

    assertThat(prepared.exclusions().get(ExclusionReason.VOLATILITY_OUT_OF_RANGE)).isEqualTo(1);
    assertThat(prepared.contracts()).hasSize(40);
  }

  @Test
  void assigns_buckets_and_days() {
    PreparedContract contract =
        find(prepare(snapshot(0.01, 0.01), 0), OptionType.PUT, SPOT * 0.85, 30);

    assertThat(contract.tenor()).isEqualTo(TenorBucket.UP_TO_30_DAYS);
    assertThat(contract.moneyness()).isEqualTo(MoneynessBucket.PUT_WING);
    assertThat(contract.days()).isEqualTo(30);
    assertThat(contract.years()).isEqualTo(30.0 / 365.0);
    assertThat(contract.expiry()).isEqualTo(DATE.plusDays(30));
  }

  @Test
  void vega_is_the_black_scholes_vega_at_the_market_volatility() {
    PreparedSnapshot prepared = prepare(snapshot(0.01, 0.01), 0.03);

    assertThat(prepared.contracts())
        .allSatisfy(contract -> {
          double years = TimeToExpiry.years(DATE, contract.expiry(), 0);
          double expected =
              BlackScholes.value(
                      contract.type(),
                      SPOT,
                      contract.strike(),
                      years,
                      contract.marketVolatility(),
                      CURVE.rate(years),
                      0.01)
                  .vega();
          assertThat(contract.vega()).isCloseTo(expected, within(1e-12));
          assertThat(contract.vega()).isPositive();
        });
  }

  @Test
  void same_inputs_same_result_in_the_canonical_order() {
    MarketSnapshot snapshot = snapshot(0.01, 0.01);

    PreparedSnapshot first = prepare(snapshot, 0);
    PreparedSnapshot second = prepare(snapshot, 0);

    assertThat(first).isEqualTo(second);
    assertThat(first.contracts())
        .extracting(PreparedContract::type, PreparedContract::strike, PreparedContract::expiry)
        .containsExactlyElementsOf(
            snapshot.contracts().stream()
                .map(q -> Tuple.tuple(q.type(), q.strike(), q.expiry()))
                .toList());
  }
}
