package com.simulator.service;

import com.simulator.domain.calibration.CalibrationResult;
import com.simulator.domain.calibration.ComparisonSummary;
import java.util.List;

public record CalibrationReport(
    CalibrationResult result,
    ComparisonSummary flatRateFit,
    ComparisonSummary flatRateValidation,
    double fallbackRate,
    List<String> fitSymbols) {}
