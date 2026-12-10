package com.simulator.api.response;

import java.util.List;

public record AssetProfileDto(String id, String name, List<ModelParameterValueDto> values) {}
