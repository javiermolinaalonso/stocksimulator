package com.simulator.domain.market;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.simulator.support.TestMarketData;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

class MarketHistoryTest {

  @Test
  void keeps_symbol_name_currency_and_sessions() {
    MarketHistory history = TestMarketData.history("AAPL");

    assertThat(history.symbol()).isEqualTo("AAPL");
    assertThat(history.name()).isEqualTo("Apple Inc.");
    assertThat(history.currency()).isEqualTo("USD");
    assertThat(history.sessions()).isEqualTo(TestMarketData.AAPL_SESSIONS);
  }

  @Test
  void accepts_a_missing_currency_and_no_sessions() {
    MarketHistory history = new MarketHistory("AAPL", "Apple Inc.", null, List.of());

    assertThat(history.currency()).isNull();
    assertThat(history.sessions()).isEmpty();
  }

  @ParameterizedTest
  @MethodSource("blankSymbolOrName")
  void rejects_blank_symbol_or_name(String symbol, String name) {
    assertThatThrownBy(() -> new MarketHistory(symbol, name, "USD", TestMarketData.AAPL_SESSIONS))
        .isInstanceOf(IllegalArgumentException.class);
  }

  static Stream<Arguments> blankSymbolOrName() {
    return Stream.of(null, "", "  ")
        .flatMap(
            blank -> Stream.of(Arguments.of(blank, "Apple Inc."), Arguments.of("AAPL", blank)));
  }

  @Test
  void rejects_null_sessions() {
    assertThatThrownBy(() -> new MarketHistory("AAPL", "Apple Inc.", "USD", null))
        .isInstanceOf(NullPointerException.class);
  }

  @Test
  void sessions_are_an_immutable_copy() {
    List<MarketSession> original = new ArrayList<>(TestMarketData.AAPL_SESSIONS);
    MarketHistory history = new MarketHistory("AAPL", "Apple Inc.", "USD", original);

    original.clear();

    assertThat(history.sessions()).isEqualTo(TestMarketData.AAPL_SESSIONS);
    assertThatThrownBy(() -> history.sessions().add(TestMarketData.AAPL_SESSIONS.get(0)))
        .isInstanceOf(UnsupportedOperationException.class);
  }
}
