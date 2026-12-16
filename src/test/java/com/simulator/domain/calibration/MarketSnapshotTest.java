package com.simulator.domain.calibration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.simulator.domain.option.OptionType;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class MarketSnapshotTest {

  private static final LocalDate DATE = LocalDate.of(2026, 12, 15);
  private static final LocalDate NEAR = LocalDate.of(2026, 12, 18);
  private static final LocalDate FAR = LocalDate.of(2027, 1, 15);

  private static MarketOptionQuote quote(OptionType type, double strike, LocalDate expiry) {
    return new MarketOptionQuote(type, strike, expiry, 1.0, 1.2);
  }

  private static MarketSnapshot snapshot(Double dividend, List<MarketOptionQuote> contracts) {
    return new MarketSnapshot("SPY", DATE, 690.0, dividend, contracts);
  }

  @Test
  void contracts_in_canonical_order() {
    var unordered =
        List.of(
            quote(OptionType.PUT, 700, FAR),
            quote(OptionType.PUT, 690, NEAR),
            quote(OptionType.CALL, 710, NEAR),
            quote(OptionType.CALL, 690, NEAR),
            quote(OptionType.CALL, 690, FAR),
            quote(OptionType.PUT, 680, NEAR));

    var ordered = snapshot(null, unordered).contracts();

    assertThat(ordered)
        .containsExactly(
            quote(OptionType.CALL, 690, NEAR),
            quote(OptionType.CALL, 710, NEAR),
            quote(OptionType.PUT, 680, NEAR),
            quote(OptionType.PUT, 690, NEAR),
            quote(OptionType.CALL, 690, FAR),
            quote(OptionType.PUT, 700, FAR));
  }

  @Test
  void contracts_are_an_immutable_copy() {
    var source = new ArrayList<>(List.of(quote(OptionType.CALL, 690, NEAR)));
    var snapshot = snapshot(null, source);

    source.add(quote(OptionType.CALL, 700, NEAR));

    assertThat(snapshot.contracts()).hasSize(1);
    assertThatThrownBy(() -> snapshot.contracts().add(quote(OptionType.PUT, 1, NEAR)))
        .isInstanceOf(UnsupportedOperationException.class);
  }

  @Test
  void rejects_duplicated_contract() {
    var duplicated =
        List.of(
            new MarketOptionQuote(OptionType.CALL, 690, NEAR, 1.0, 1.2),
            new MarketOptionQuote(OptionType.CALL, 690, NEAR, 2.0, 2.2));

    assertThatThrownBy(() -> snapshot(null, duplicated))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @ParameterizedTest
  @ValueSource(strings = {"", "   "})
  void rejects_blank_symbol(String symbol) {
    assertThatThrownBy(() -> new MarketSnapshot(symbol, DATE, 690, null, List.of()))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @ParameterizedTest
  @CsvSource({"0.0", "-1.0", "NaN", "Infinity"})
  void rejects_non_positive_or_non_finite_spot(double spot) {
    assertThatThrownBy(() -> new MarketSnapshot("SPY", DATE, spot, null, List.of()))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void rejects_null_symbol_date_or_contracts() {
    assertThatThrownBy(() -> new MarketSnapshot(null, DATE, 690, null, List.of()))
        .isInstanceOf(NullPointerException.class);
    assertThatThrownBy(() -> new MarketSnapshot("SPY", null, 690, null, List.of()))
        .isInstanceOf(NullPointerException.class);
    assertThatThrownBy(() -> new MarketSnapshot("SPY", DATE, 690, null, null))
        .isInstanceOf(NullPointerException.class);
  }

  @Test
  void empty_contract_list_is_allowed() {
    assertThatCode(() -> snapshot(null, List.of())).doesNotThrowAnyException();
    assertThat(snapshot(null, List.of()).contracts()).isEmpty();
  }

  @ParameterizedTest
  @ValueSource(doubles = {0.0125, 0.0})
  void market_dividend_is_used_when_present(double dividend) {
    var snapshot = snapshot(dividend, List.of());

    assertThat(snapshot.hasMarketDividend()).isTrue();
    assertThat(snapshot.dividendYieldOr(0.02)).isEqualTo(dividend);
  }

  @Test
  void missing_dividend_falls_back() {
    var snapshot = snapshot(null, List.of());

    assertThat(snapshot.hasMarketDividend()).isFalse();
    assertThat(snapshot.dividendYieldOr(0.02)).isEqualTo(0.02);
  }

  @ParameterizedTest
  @ValueSource(doubles = {-0.01, Double.NaN, Double.POSITIVE_INFINITY})
  void rejects_invalid_dividend(double dividend) {
    assertThatThrownBy(() -> snapshot(dividend, List.of()))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void equal_snapshots_are_equal() {
    var contracts = List.of(quote(OptionType.CALL, 690, NEAR));

    assertThat(snapshot(0.0125, contracts)).isEqualTo(snapshot(0.0125, contracts));
    assertThat(snapshot(null, contracts)).isEqualTo(snapshot(null, contracts));
    assertThat(snapshot(null, contracts)).isNotEqualTo(snapshot(0.0, contracts));
  }
}
