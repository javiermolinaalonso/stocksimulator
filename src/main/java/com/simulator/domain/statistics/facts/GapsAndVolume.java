package com.simulator.domain.statistics.facts;

import com.simulator.domain.statistics.Correlation;
import com.simulator.domain.statistics.Moments;
import java.util.List;

public record GapsAndVolume(
    double gapMean,
    double gapStandardDeviation,
    double gapKurtosis,
    FrequencyHistogram gapHistogram,
    double volumeCorrelation)
    implements FactSection {

  public static GapsAndVolume of(List<ReturnSeries> paths) {
    List<Moments> gapMoments = paths.stream().map(path -> Moments.of(path.gaps())).toList();
    double gapMean = PathAverages.mean(gapMoments, Moments::mean);
    double gapStandardDeviation = PathAverages.mean(gapMoments, Moments::sampleStandardDeviation);
    return new GapsAndVolume(
        gapMean,
        gapStandardDeviation,
        PathAverages.mean(gapMoments, Moments::kurtosis),
        FrequencyHistogram.of(
            paths.stream().map(ReturnSeries::gaps).toList(), gapMean, gapStandardDeviation),
        PathAverages.mean(
            paths, path -> Correlation.pearson(path.volumes(), path.absoluteReturns())));
  }
}
