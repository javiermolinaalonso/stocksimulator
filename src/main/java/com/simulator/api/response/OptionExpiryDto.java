package com.simulator.api.response;

import java.time.LocalDate;
import java.util.List;

public record OptionExpiryDto(
    LocalDate expiry, OptionTenorDto tenor, int daysToExpiry, List<OptionStrikeDto> strikes) {}
