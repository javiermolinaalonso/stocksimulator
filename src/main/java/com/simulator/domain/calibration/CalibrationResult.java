package com.simulator.domain.calibration;

import com.simulator.domain.option.EquitySurfaceProfile;

public record CalibrationResult(
    EquitySurfaceProfile baseline,
    EquitySurfaceProfile best,
    ComparisonSummary baselineFit,
    ComparisonSummary bestFit,
    ComparisonSummary baselineValidation,
    ComparisonSummary bestValidation,
    int evaluatedProfiles) {}
