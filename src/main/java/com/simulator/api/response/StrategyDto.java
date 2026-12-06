package com.simulator.api.response;

import java.util.List;

public record StrategyDto(String id, String name, List<StrategyParameterDto> parameters) {}
