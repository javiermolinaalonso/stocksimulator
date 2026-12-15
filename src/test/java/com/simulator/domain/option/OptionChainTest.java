package com.simulator.domain.option;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class OptionChainTest {

  private static final LocalDate SESSION = LocalDate.of(2026, 3, 2);
  private static final LocalDate EXPIRY = LocalDate.of(2026, 3, 20);

  private static OptionQuote quote() {
    var valuation = new OptionValuation(1, 0.5, 0.1, -0.01, 0.2);
    return new OptionQuote(0.9, 1, 1.1, 0.3, valuation, 10, 20);
  }

  private static OptionChainStrike strike() {
    return new OptionChainStrike(100, quote(), quote());
  }

  private static OptionChainExpiry expiry(List<OptionChainStrike> strikes) {
    return new OptionChainExpiry(EXPIRY, ExpiryTenor.MONTHLY, 18.0 / 365, strikes);
  }

  @Test
  void strike_rejects_null_quotes() {
    assertThatThrownBy(() -> new OptionChainStrike(100, null, quote()))
        .isInstanceOf(NullPointerException.class);
    assertThatThrownBy(() -> new OptionChainStrike(100, quote(), null))
        .isInstanceOf(NullPointerException.class);
  }

  @Test
  void expiry_copies_its_strikes() {
    var strikes = new ArrayList<>(List.of(strike()));
    var expiry = expiry(strikes);

    strikes.add(strike());

    assertThat(expiry.strikes()).hasSize(1);
  }

  @Test
  void expiry_rejects_nulls() {
    assertThatThrownBy(() -> new OptionChainExpiry(null, ExpiryTenor.MONTHLY, 1, List.of()))
        .isInstanceOf(NullPointerException.class);
    assertThatThrownBy(() -> new OptionChainExpiry(EXPIRY, null, 1, List.of()))
        .isInstanceOf(NullPointerException.class);
    assertThatThrownBy(() -> new OptionChainExpiry(EXPIRY, ExpiryTenor.MONTHLY, 1, null))
        .isInstanceOf(NullPointerException.class);
  }

  @Test
  void chain_copies_its_expiries() {
    var expiries = new ArrayList<>(List.of(expiry(List.of(strike()))));
    var chain = new OptionChain(SESSION, 100, 0.04, expiries);

    expiries.add(expiry(List.of()));

    assertThat(chain.expiries()).hasSize(1);
  }

  @Test
  void chain_rejects_nulls() {
    assertThatThrownBy(() -> new OptionChain(null, 100, 0.04, List.of()))
        .isInstanceOf(NullPointerException.class);
    assertThatThrownBy(() -> new OptionChain(SESSION, 100, 0.04, null))
        .isInstanceOf(NullPointerException.class);
  }
}
