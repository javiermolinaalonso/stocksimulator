package com.simulator.api.response;

public record RangeSummaryDto(
    int cases,
    int independentWindows,
    RangeShareDto insideInner,
    RangeShareDto outerOnly,
    RangeShareDto below,
    RangeShareDto above,
    RangeMissesDto missesBelow,
    RangeMissesDto missesAbove,
    RangeTouchesDto touches,
    RangeWidthDto innerWidth,
    RangeWidthDto outerWidth) {}
