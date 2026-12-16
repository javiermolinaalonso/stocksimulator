package com.simulator.domain.calibration;

import com.simulator.domain.option.OptionType;
import java.time.LocalDate;

public record PreparedContract(
    OptionType type,
    double strike,
    LocalDate expiry,
    long days,
    double years,
    TenorBucket tenor,
    MoneynessBucket moneyness,
    double marketVolatility,
    double vega) {}
