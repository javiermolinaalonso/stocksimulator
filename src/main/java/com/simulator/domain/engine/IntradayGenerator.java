package com.simulator.domain.engine;

import com.simulator.domain.model.Candle;
import java.time.LocalDate;

public interface IntradayGenerator {

  Candle generate(
      LocalDate date,
      double open,
      double close,
      double logVolatility,
      long volume,
      RandomProvider random);
}
