package com.simulator.domain.port;

import com.simulator.domain.rates.RatePoint;
import java.util.List;

public interface RateCurveRepository {

  // Sustituye el punto existente de la misma fecha y serie.
  void saveAll(List<RatePoint> points);

  // Ordenados por fecha y serie.
  List<RatePoint> findAll();
}
