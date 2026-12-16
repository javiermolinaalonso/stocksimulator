package com.simulator.service;

import com.simulator.domain.port.RateCurveRepository;
import com.simulator.domain.rates.RateCurve;
import com.simulator.domain.rates.RateCurveHistory;
import com.simulator.domain.rates.RatePoint;
import com.simulator.domain.rates.RateQuote;
import com.simulator.domain.rates.RateSeries;
import com.simulator.service.properties.OptionChainProperties;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;

public class RateCurveService {

  private final RateCurveRepository repository;
  private final OptionChainProperties properties;

  public RateCurveService(RateCurveRepository repository, OptionChainProperties properties) {
    this.repository = Objects.requireNonNull(repository, "repository");
    this.properties = Objects.requireNonNull(properties, "properties");
  }

  public RateCurve at(LocalDate session) {
    Objects.requireNonNull(session, "session");
    return new RateCurveHistory(repository.findAll(), properties.riskFreeRate()).at(session);
  }

  public RateCurve fallback() {
    return RateCurve.flat(properties.riskFreeRate());
  }

  public int importQuotes(RateSeries series, List<RateQuote> quotes) {
    Objects.requireNonNull(series, "series");
    Objects.requireNonNull(quotes, "quotes");
    // Se convierte todo antes de guardar: una cotización inválida no deja una importación a medias.
    List<RatePoint> points =
        quotes.stream().map(quote -> series.point(quote.date(), quote.quote())).toList();
    repository.saveAll(points);
    return points.size();
  }
}
