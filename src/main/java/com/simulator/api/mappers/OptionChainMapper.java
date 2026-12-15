package com.simulator.api.mappers;

import static com.simulator.api.mappers.BacktestMapper.round;

import com.simulator.api.response.OptionChainDto;
import com.simulator.api.response.OptionContractDto;
import com.simulator.api.response.OptionExpiryDto;
import com.simulator.api.response.OptionStrikeDto;
import com.simulator.api.response.OptionTenorDto;
import com.simulator.domain.option.OptionChain;
import com.simulator.domain.option.OptionChainExpiry;
import com.simulator.domain.option.OptionChainStrike;
import com.simulator.domain.option.OptionQuote;
import com.simulator.service.OptionChainReport;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;

public final class OptionChainMapper {

  private static final int PRICE_SCALE = 4;
  private static final int GAMMA_SCALE = 6;

  private OptionChainMapper() {}

  public static OptionChainDto toResponse(OptionChainReport report) {
    OptionChain chain = report.chain();
    return new OptionChainDto(
        report.simulationId(),
        report.ticker(),
        report.pathIndex(),
        chain.session(),
        round(chain.spot(), PRICE_SCALE),
        chain.riskFreeRate(),
        chain.expiries().stream().map(expiry -> toExpiry(chain.session(), expiry)).toList());
  }

  private static OptionExpiryDto toExpiry(LocalDate session, OptionChainExpiry expiry) {
    return new OptionExpiryDto(
        expiry.expiry(),
        OptionTenorDto.valueOf(expiry.tenor().name()),
        (int) ChronoUnit.DAYS.between(session, expiry.expiry()),
        expiry.strikes().stream().map(OptionChainMapper::toStrike).toList());
  }

  private static OptionStrikeDto toStrike(OptionChainStrike strike) {
    return new OptionStrikeDto(
        strike.strike(), toContract(strike.call()), toContract(strike.put()));
  }

  private static OptionContractDto toContract(OptionQuote quote) {
    return new OptionContractDto(
        round(quote.bid(), PRICE_SCALE),
        round(quote.mid(), PRICE_SCALE),
        round(quote.ask(), PRICE_SCALE),
        round(quote.impliedVolatility(), PRICE_SCALE),
        round(quote.valuation().delta(), PRICE_SCALE),
        round(quote.valuation().gamma(), GAMMA_SCALE),
        round(quote.valuation().theta(), PRICE_SCALE),
        round(quote.valuation().vega(), PRICE_SCALE),
        quote.volume(),
        quote.openInterest());
  }
}
