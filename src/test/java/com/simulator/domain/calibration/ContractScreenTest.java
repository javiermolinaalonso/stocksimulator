package com.simulator.domain.calibration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.simulator.domain.option.OptionType;
import com.simulator.domain.option.TimeToExpiry;
import com.simulator.domain.rates.RateCurve;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class ContractScreenTest {

  private static final double SPOT = 100;
  private static final LocalDate DATE = LocalDate.of(2026, 1, 5);
  private static final LocalDate EXPIRY = LocalDate.of(2026, 2, 4);
  private static final RateCurve FLAT = RateCurve.flat(0.04);
  private static final ContractScreen SCREEN = new ContractScreen(0.25);

  private static Optional<ExclusionReason> screen(MarketOptionQuote quote) {
    return SCREEN.exclusion(quote, DATE, SPOT, FLAT, 0);
  }

  private static MarketOptionQuote call(double strike, LocalDate expiry, double bid, double ask) {
    return new MarketOptionQuote(OptionType.CALL, strike, expiry, bid, ask);
  }

  @Test
  void accepts_a_liquid_contract() {
    assertThat(screen(call(100, EXPIRY, 2.40, 2.50))).isEmpty();
  }

  @ParameterizedTest
  @CsvSource({"2026-01-05", "2026-01-02"})
  void expired_contract(LocalDate expiry) {
    assertThat(screen(call(100, expiry, 2.40, 2.50))).contains(ExclusionReason.EXPIRED);
  }

  @ParameterizedTest
  @CsvSource({"0, 2.5", "2.4, 0"})
  void zero_bid_or_ask(double bid, double ask) {
    assertThat(screen(call(100, EXPIRY, bid, ask))).contains(ExclusionReason.ZERO_PRICE);
  }

  @Test
  void crossed_quote() {
    assertThat(screen(call(100, EXPIRY, 2.6, 2.5))).contains(ExclusionReason.CROSSED);
  }

  @Test
  void wide_spread() {
    assertThat(screen(call(100, EXPIRY, 1.0, 2.0))).contains(ExclusionReason.WIDE_SPREAD);
  }

  @Test
  void accepts_a_spread_exactly_at_the_threshold() {
    assertThat(screen(call(100, EXPIRY, 7.0, 9.0))).isEmpty();
  }

  @Test
  void below_the_no_arbitrage_floor() {
    assertThat(screen(call(50, EXPIRY, 49.0, 49.2))).contains(ExclusionReason.ARBITRAGE_BOUNDS);
  }

  @Test
  void above_the_no_arbitrage_cap() {
    assertThat(screen(call(100, EXPIRY, 100.5, 101))).contains(ExclusionReason.ARBITRAGE_BOUNDS);
  }

  @Test
  void uses_the_rate_of_the_expiry() {
    RateCurve steep =
        RateCurve.of(List.of(new RateCurve.Node(0.25, 0.0), new RateCurve.Node(5.0, 0.10)));
    LocalDate expiry = DATE.plusYears(4);
    double years = TimeToExpiry.years(DATE, expiry, 0);
    double mid = 100 * Math.exp(-steep.rate(years) * years) * 1.001;
    MarketOptionQuote put =
        new MarketOptionQuote(OptionType.PUT, 100, expiry, mid - 0.01, mid + 0.01);

    assertThat(SCREEN.exclusion(put, DATE, SPOT, steep, 0))
        .contains(ExclusionReason.ARBITRAGE_BOUNDS);
    assertThat(SCREEN.exclusion(put, DATE, SPOT, RateCurve.flat(0.0), 0)).isEmpty();
  }

  @Test
  void uses_the_dividend_yield() {
    MarketOptionQuote quote = call(100, EXPIRY, 99.79, 99.81);

    assertThat(SCREEN.exclusion(quote, DATE, SPOT, FLAT, 0.05))
        .contains(ExclusionReason.ARBITRAGE_BOUNDS);
    assertThat(SCREEN.exclusion(quote, DATE, SPOT, FLAT, 0)).isEmpty();
  }

  @Test
  void checks_expiry_before_zero_price() {
    assertThat(screen(call(100, DATE, 0, 2.5))).contains(ExclusionReason.EXPIRED);
  }

  @Test
  void checks_zero_price_before_crossed() {
    assertThat(screen(call(100, EXPIRY, 2.6, 0))).contains(ExclusionReason.ZERO_PRICE);
  }

  @Test
  void checks_crossed_before_wide_spread() {
    assertThat(screen(call(100, EXPIRY, 9.0, 1.0))).contains(ExclusionReason.CROSSED);
  }

  @Test
  void checks_wide_spread_before_arbitrage_bounds() {
    assertThat(screen(call(100, EXPIRY, 100.0, 300.0))).contains(ExclusionReason.WIDE_SPREAD);
  }

  @ParameterizedTest
  @ValueSource(doubles = {0, -0.1, Double.NaN, Double.POSITIVE_INFINITY})
  void rejects_invalid_threshold(double threshold) {
    assertThatThrownBy(() -> new ContractScreen(threshold))
        .isInstanceOf(IllegalArgumentException.class);
  }
}
