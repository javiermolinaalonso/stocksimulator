package com.simulator.domain.option;

import com.simulator.domain.engine.RandomProvider;
import com.simulator.domain.model.Candle;
import com.simulator.domain.model.SimulatedPath;
import com.simulator.domain.rates.RateCurve;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.LongFunction;

public final class OptionChains {

  // La cadena se cotiza al cierre: no queda fracción de sesión por transcurrir.
  private static final double AT_THE_CLOSE = 0;
  private static final double MIN_SCALE_YEARS = 1 / TimeToExpiry.DAYS_PER_YEAR;

  private record Market(
      ImpliedVolatilitySurface surface,
      LocalDate session,
      double spot,
      RateCurve rates,
      long scenarioSeed,
      long underlyingVolume) {}

  private record Maturity(LocalDate expiry, double years, double scale) {}

  private final OptionExpiryCalendar calendar;
  private final ImpliedVolatilitySurfaces surfaces;
  private final OptionSpread spread;
  private final OptionActivity activity;

  public OptionChains(
      OptionExpiryCalendar calendar,
      ImpliedVolatilitySurfaces surfaces,
      OptionSpreadParameters spreadParameters,
      OptionActivityParameters activityParameters,
      LongFunction<RandomProvider> randomFactory) {
    this.calendar = Objects.requireNonNull(calendar, "El calendario de vencimientos");
    this.surfaces = Objects.requireNonNull(surfaces, "Las superficies de volatilidad");
    this.spread = new OptionSpread(spreadParameters);
    this.activity = new OptionActivity(activityParameters, randomFactory);
  }

  public OptionChain at(
      UUID assetId,
      SimulatedPath path,
      int sessionIndex,
      RateCurve rates,
      List<ScheduledEventMove> events) {
    return assemble(assetId, path, sessionIndex, rates, calendar::expiries, events);
  }

  public OptionChain at(
      UUID assetId,
      SimulatedPath path,
      int sessionIndex,
      RateCurve rates,
      LocalDate expiry,
      List<ScheduledEventMove> events) {
    Objects.requireNonNull(expiry, "El vencimiento");
    return assemble(
        assetId, path, sessionIndex, rates, session -> onlyListed(session, expiry), events);
  }

  // Sin estado ni caché: la cadena es función pura de las velas hasta la sesión, de la identidad
  // del camino y de los eventos vigentes. La superficie se pide antes que la vela porque es ella
  // quien valida el índice de sesión.
  private OptionChain assemble(
      UUID assetId,
      SimulatedPath path,
      int sessionIndex,
      RateCurve rates,
      Function<LocalDate, List<LocalDate>> expiriesOf,
      List<ScheduledEventMove> events) {
    Objects.requireNonNull(assetId, "assetId");
    Objects.requireNonNull(path, "path");
    Objects.requireNonNull(rates, "La curva de tipos");
    ImpliedVolatilitySurface surface = surfaces.at(path.candles(), sessionIndex, events);
    Candle candle = path.candles().get(sessionIndex);
    Market market =
        new Market(
            surface,
            candle.date(),
            candle.close(),
            rates,
            OptionActivity.scenarioSeed(assetId, path.index()),
            candle.volume());
    List<OptionChainExpiry> expiries =
        expiriesOf.apply(market.session()).stream()
            .map(expiry -> expiryOf(market, expiry))
            .toList();
    // La cabecera informa del tipo del tramo corto: cada vencimiento descuenta con el suyo.
    return new OptionChain(market.session(), market.spot(), rates.rate(0), expiries);
  }

  private List<LocalDate> onlyListed(LocalDate session, LocalDate expiry) {
    if (!calendar.expiries(session).contains(expiry)) {
      throw new InvalidOptionParametersException(
          "El vencimiento " + expiry + " no se lista en la sesión " + session);
    }
    return List.of(expiry);
  }

  private OptionChainExpiry expiryOf(Market market, LocalDate expiry) {
    double years = TimeToExpiry.years(market.session(), expiry, AT_THE_CLOSE);
    // El suelo de un día evita dividir por 0 en el 0DTE al cierre, donde T = 0.
    double scale =
        market.surface().atmVolatility(years) * Math.sqrt(Math.max(years, MIN_SCALE_YEARS));
    Maturity maturity = new Maturity(expiry, years, scale);
    // Un solo ActivityLevels por vencimiento y tipo: el ruido es común a todos sus strikes.
    ActivityLevels callLevels = levels(market, maturity, OptionType.CALL);
    ActivityLevels putLevels = levels(market, maturity, OptionType.PUT);
    List<OptionChainStrike> strikes =
        OptionStrikeGrid.strikes(market.spot(), market.session(), expiry).stream()
            .map(strike -> strikeOf(market, maturity, strike, callLevels, putLevels))
            .toList();
    return new OptionChainExpiry(expiry, ExpiryTenor.of(market.session(), expiry), years, strikes);
  }

  private ActivityLevels levels(Market market, Maturity maturity, OptionType type) {
    return activity.levels(
        market.scenarioSeed(),
        market.session(),
        maturity.expiry(),
        type,
        market.underlyingVolume(),
        maturity.years());
  }

  private OptionChainStrike strikeOf(
      Market market,
      Maturity maturity,
      double strike,
      ActivityLevels callLevels,
      ActivityLevels putLevels) {
    double volatility =
        market.surface().volatility(market.spot(), strike, maturity.expiry(), AT_THE_CLOSE);
    // La distancia se mide en desviaciones típicas del subyacente hasta el vencimiento.
    double distance = (Math.log(strike) - Math.log(market.spot())) / maturity.scale();
    return new OptionChainStrike(
        strike,
        quote(market, maturity, OptionType.CALL, strike, volatility, distance, callLevels),
        quote(market, maturity, OptionType.PUT, strike, volatility, -distance, putLevels));
  }

  // distance es la distancia OTM del contrato: positiva en el ala OTM de su tipo. La actividad
  // depende de |distance|, así que no necesita saber el tipo.
  private OptionQuote quote(
      Market market,
      Maturity maturity,
      OptionType type,
      double strike,
      double volatility,
      double distance,
      ActivityLevels levels) {
    OptionValuation valuation =
        BlackScholes.value(
            type,
            market.spot(),
            strike,
            maturity.years(),
            volatility,
            market.rates().rate(maturity.years()),
            surfaces.dividendYield());
    // En el ala lejana S·N(d1) − K·e^(−rT)·N(d2) puede dar un negativo ínfimo por cancelación y
    // OptionQuote exige mid >= 0.
    double mid = Math.max(0, valuation.price());
    BidAsk bidAsk = spread.around(mid, market.spot(), distance);
    return new OptionQuote(
        bidAsk.bid(),
        mid,
        bidAsk.ask(),
        volatility,
        valuation,
        levels.volume(distance),
        levels.openInterest(distance));
  }
}
