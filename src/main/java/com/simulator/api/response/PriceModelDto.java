package com.simulator.api.response;

import java.util.List;

public record PriceModelDto(String id, String name, List<StrategyParameterDto> parameters) {}
