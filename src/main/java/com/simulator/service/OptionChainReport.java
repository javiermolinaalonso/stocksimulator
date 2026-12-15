package com.simulator.service;

import com.simulator.domain.option.OptionChain;
import java.util.UUID;

public record OptionChainReport(
    UUID simulationId, String ticker, int pathIndex, OptionChain chain) {}
