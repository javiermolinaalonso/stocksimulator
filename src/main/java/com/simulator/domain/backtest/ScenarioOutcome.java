package com.simulator.domain.backtest;

public record ScenarioOutcome(int index, long seed, double finalPrice, BacktestMetrics metrics) {}
