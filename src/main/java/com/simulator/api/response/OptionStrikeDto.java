package com.simulator.api.response;

public record OptionStrikeDto(double strike, OptionContractDto call, OptionContractDto put) {}
