package com.simulator.api.response;

import java.util.List;

public record PathDto(int index, List<CandleDto> candles) {}
