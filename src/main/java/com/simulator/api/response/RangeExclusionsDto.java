package com.simulator.api.response;

public record RangeExclusionsDto(
    int insufficientHistory, int insufficientFuture, int estimationFailed) {}
