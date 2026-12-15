package com.simulator.api.mappers;

import static org.assertj.core.api.Assertions.assertThat;

import com.simulator.api.response.OptionChainDto;
import com.simulator.api.response.OptionContractDto;
import com.simulator.api.response.OptionExpiryDto;
import com.simulator.api.response.OptionStrikeDto;
import com.simulator.api.response.OptionTenorDto;
import com.simulator.domain.option.ExpiryTenor;
import com.simulator.domain.option.OptionChain;
import com.simulator.domain.option.OptionChainExpiry;
import com.simulator.domain.option.OptionChainStrike;
import com.simulator.domain.option.OptionQuote;
import com.simulator.domain.option.OptionValuation;
import com.simulator.service.OptionChainReport;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

class OptionChainMapperTest {

  private static final UUID ID = UUID.fromString("00000000-0000-0000-0000-000000000042");
  private static final LocalDate SESSION = LocalDate.parse("2026-03-02");
  private static final LocalDate EXPIRY = LocalDate.parse("2026-03-20");

  private static OptionQuote quote() {
    return new OptionQuote(
        1.23454,
        1.23455,
        1.2346449,
        0.253449,
        new OptionValuation(1.23455, 0.512345, 0.0123456789, -0.0123456, 0.0987654),
        7,
        9);
  }

  private static OptionChainReport report(ExpiryTenor tenor, LocalDate expiry) {
    OptionChainStrike strike = new OptionChainStrike(0.501, quote(), quote());
    OptionChain chain =
        new OptionChain(
            SESSION,
            100.12344,
            0.04,
            List.of(new OptionChainExpiry(expiry, tenor, 0.05, List.of(strike))));
    return new OptionChainReport(ID, "ABC", 1, chain);
  }

  private static OptionContractDto call() {
    OptionChainDto dto = OptionChainMapper.toResponse(report(ExpiryTenor.MONTHLY, EXPIRY));
    return dto.expiries().getFirst().strikes().getFirst().call();
  }

  @Test
  void rounds_prices_and_greeks_at_the_edge() {
    OptionContractDto contract = call();

    assertThat(contract.bid()).isEqualTo(1.2345);
    assertThat(contract.mid()).isEqualTo(1.2346);
    assertThat(contract.ask()).isEqualTo(1.2346);
    assertThat(contract.impliedVolatility()).isEqualTo(0.2534);
    assertThat(contract.delta()).isEqualTo(0.5123);
    assertThat(contract.gamma()).isEqualTo(0.012346);
    assertThat(contract.theta()).isEqualTo(-0.0123);
    assertThat(contract.vega()).isEqualTo(0.0988);
    assertThat(contract.volume()).isEqualTo(7L);
    assertThat(contract.openInterest()).isEqualTo(9L);
  }

  @Test
  void maps_put_and_call_and_leaves_strike_unrounded() {
    OptionChainDto dto = OptionChainMapper.toResponse(report(ExpiryTenor.MONTHLY, EXPIRY));

    OptionExpiryDto expiry = dto.expiries().getFirst();
    OptionStrikeDto strike = expiry.strikes().getFirst();
    assertThat(strike.strike()).isEqualTo(0.501);
    assertThat(strike.put()).isEqualTo(strike.call());
    assertThat(expiry.expiry()).isEqualTo(EXPIRY);
    assertThat(expiry.tenor()).isEqualTo(OptionTenorDto.MONTHLY);
    assertThat(expiry.daysToExpiry()).isEqualTo(18);
  }

  @ParameterizedTest
  @EnumSource(ExpiryTenor.class)
  void maps_every_tenor(ExpiryTenor tenor) {
    OptionChainDto dto = OptionChainMapper.toResponse(report(tenor, EXPIRY));

    assertThat(dto.expiries().getFirst().tenor().name()).isEqualTo(tenor.name());
  }

  @Test
  void zero_dte_has_zero_days_to_expiry() {
    OptionChainDto dto = OptionChainMapper.toResponse(report(ExpiryTenor.ZERO_DTE, SESSION));

    assertThat(dto.expiries().getFirst().daysToExpiry()).isZero();
  }

  @Test
  void report_fields() {
    OptionChainDto dto = OptionChainMapper.toResponse(report(ExpiryTenor.MONTHLY, EXPIRY));

    assertThat(dto.simulationId()).isEqualTo(ID);
    assertThat(dto.ticker()).isEqualTo("ABC");
    assertThat(dto.pathIndex()).isEqualTo(1);
    assertThat(dto.session()).isEqualTo(SESSION);
    assertThat(dto.spot()).isEqualTo(100.1234);
    assertThat(dto.riskFreeRate()).isEqualTo(0.04);
    assertThat(dto.expiries()).hasSize(1);
  }
}
