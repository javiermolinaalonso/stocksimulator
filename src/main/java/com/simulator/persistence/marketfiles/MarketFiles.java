package com.simulator.persistence.marketfiles;

import com.simulator.domain.calibration.MarketSnapshot;
import com.simulator.domain.model.Candle;
import com.simulator.domain.rates.RateQuote;
import com.simulator.domain.rates.RateSeries;
import java.util.List;
import java.util.Map;
import java.util.SortedMap;

public record MarketFiles(
    Map<RateSeries, List<RateQuote>> rates,
    SortedMap<String, List<Candle>> candles,
    List<MarketSnapshot> snapshots) {}
