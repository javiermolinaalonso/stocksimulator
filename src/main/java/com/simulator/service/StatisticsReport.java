package com.simulator.service;

import com.simulator.domain.model.SimulationResult;
import com.simulator.domain.statistics.facts.StylizedFacts;

// pathIndex es null cuando facts es la media de todos los caminos (CA-7).
public record StatisticsReport(
    SimulationResult simulation, Integer pathIndex, StylizedFacts facts) {}
