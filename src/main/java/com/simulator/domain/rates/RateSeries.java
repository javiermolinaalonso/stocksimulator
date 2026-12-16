package com.simulator.domain.rates;

import com.simulator.domain.option.TimeToExpiry;
import java.time.LocalDate;

/**
 * Series de tipos de la curva. Cada índice CBOE vale 10 veces el tipo del último título del Tesoro
 * subastado, de modo que {@code tipo = cotización / 1000}.
 */
public enum RateSeries {
  // Letra a 13 semanas cotizada con descuento bancario actual/360: P = 1 - d·91/360.
  IRX(RateSeries.BILL_DAYS / TimeToExpiry.DAYS_PER_YEAR) {
    @Override
    double convert(double quote) {
      double discountedFraction = quote / MAX_IRX_QUOTE;
      if (!(discountedFraction < 1)) {
        throw new IllegalArgumentException(
            "La cotización IRX " + quote + " da un precio de la letra no positivo");
      }
      // log1p evita la cancelación de 1 - d·91/360 con descuentos pequeños.
      return -Math.log1p(-discountedFraction) / tenorYears();
    }
  },
  // Nota a 5 años cotizada como bond-equivalent yield con composición semestral: (1 + y/2)^2.
  FVX(5.0) {
    @Override
    double convert(double quote) {
      double periodRate = quote / QUOTE_PER_UNIT_RATE / SEMIANNUAL_PERIODS;
      if (periodRate <= -1) {
        throw new IllegalArgumentException(
            "La cotización FVX " + quote + " da un factor de capitalización no positivo");
      }
      return SEMIANNUAL_PERIODS * Math.log1p(periodRate);
    }
  };

  private static final double QUOTE_PER_UNIT_RATE = 1000.0;
  private static final double BILL_DAYS = 91.0;
  private static final double DISCOUNT_BASIS_DAYS = 360.0;
  private static final double SEMIANNUAL_PERIODS = 2.0;
  // Cotización con la que el descuento d·91/360 llega a 1, es decir, precio cero. Dividir por ella
  // da exactamente 1 en ese punto, sin que el redondeo deje pasar un precio nulo.
  private static final double MAX_IRX_QUOTE = QUOTE_PER_UNIT_RATE * DISCOUNT_BASIS_DAYS / BILL_DAYS;

  private final double tenorYears;

  RateSeries(double tenorYears) {
    this.tenorYears = tenorYears;
  }

  public double tenorYears() {
    return tenorYears;
  }

  public double continuousRate(double quote) {
    if (!Double.isFinite(quote)) {
      throw new IllegalArgumentException("La cotización debe ser finita: " + quote);
    }
    return convert(quote);
  }

  public RatePoint point(LocalDate date, double quote) {
    return new RatePoint(date, this, continuousRate(quote));
  }

  abstract double convert(double quote);
}
