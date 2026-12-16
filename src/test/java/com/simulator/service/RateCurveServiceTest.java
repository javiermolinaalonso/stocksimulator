package com.simulator.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;
import static org.assertj.core.api.Assertions.within;

import com.simulator.domain.rates.RateCurve;
import com.simulator.domain.rates.RatePoint;
import com.simulator.domain.rates.RateQuote;
import com.simulator.domain.rates.RateSeries;
import com.simulator.service.properties.OptionChainProperties;
import com.simulator.support.FakeRateCurveRepository;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class RateCurveServiceTest {

  private static final LocalDate DAY = LocalDate.of(2026, 12, 15);
  private static final LocalDate SESSION = LocalDate.of(2026, 12, 16);
  private static final double TOLERANCE = 1e-15;

  private FakeRateCurveRepository repository;
  private RateCurveService service;

  @BeforeEach
  void setUp() {
    repository = new FakeRateCurveRepository();
    service = new RateCurveService(repository, new OptionChainProperties(0.04));
  }

  @Test
  void without_points_the_curve_is_the_configured_flat_rate() {
    assertThat(service.at(SESSION)).isEqualTo(RateCurve.flat(0.04));
  }

  @Test
  void uses_the_last_stored_curve_up_to_the_session() {
    repository.saveAll(List.of(new RatePoint(DAY, RateSeries.IRX, 0.05)));

    assertThat(service.at(SESSION).rate(RateSeries.IRX.tenorYears())).isEqualTo(0.05);
    assertThat(service.at(LocalDate.of(2026, 12, 14))).isEqualTo(RateCurve.flat(0.04));
  }

  @Test
  void fallback_is_the_configured_flat_curve() {
    assertThat(service.fallback()).isEqualTo(RateCurve.flat(0.04));
  }

  @Test
  void imports_and_converts_quotes() {
    int irx = service.importQuotes(RateSeries.IRX, List.of(new RateQuote(DAY, 42.72)));
    int fvx = service.importQuotes(RateSeries.FVX, List.of(new RateQuote(DAY, 46.73)));

    assertThat(irx).isEqualTo(1);
    assertThat(fvx).isEqualTo(1);
    List<RatePoint> saved = repository.findAll();
    assertThat(saved).hasSize(2);
    assertThat(saved.get(0).series()).isEqualTo(RateSeries.IRX);
    assertThat(saved.get(0).rate()).isCloseTo(0.04354889381879181833, within(TOLERANCE));
    assertThat(saved.get(1).series()).isEqualTo(RateSeries.FVX);
    assertThat(saved.get(1).rate()).isCloseTo(0.04619243415525643296, within(TOLERANCE));
  }

  @Test
  void reimporting_a_date_replaces_the_point() {
    service.importQuotes(RateSeries.IRX, List.of(new RateQuote(DAY, 42.72)));
    service.importQuotes(RateSeries.IRX, List.of(new RateQuote(DAY, 40.0)));

    assertThat(repository.findAll()).containsExactly(RateSeries.IRX.point(DAY, 40.0));
  }

  @Test
  void imported_quotes_feed_the_curve() {
    service.importQuotes(RateSeries.IRX, List.of(new RateQuote(DAY, 42.72)));
    service.importQuotes(RateSeries.FVX, List.of(new RateQuote(DAY, 46.73)));

    assertThat(service.at(SESSION).rate(1.0)).isCloseTo(0.04396661587887907577, within(TOLERANCE));
  }

  @Test
  void empty_import_saves_nothing() {
    assertThat(service.importQuotes(RateSeries.IRX, List.of())).isZero();
    assertThat(repository.findAll()).isEmpty();
  }

  @Test
  void invalid_quote_is_rejected_before_saving() {
    List<RateQuote> quotes = List.of(new RateQuote(DAY, 42.72), new RateQuote(SESSION, 5000.0));

    assertThatIllegalArgumentException()
        .isThrownBy(() -> service.importQuotes(RateSeries.IRX, quotes));
    assertThat(repository.findAll()).isEmpty();
  }

  @Test
  void rejects_nulls() {
    OptionChainProperties properties = new OptionChainProperties(0.04);
    assertThatNullPointerException().isThrownBy(() -> new RateCurveService(null, properties));
    assertThatNullPointerException().isThrownBy(() -> new RateCurveService(repository, null));
    assertThatNullPointerException().isThrownBy(() -> service.at(null));
    assertThatNullPointerException().isThrownBy(() -> service.importQuotes(null, List.of()));
    assertThatNullPointerException().isThrownBy(() -> service.importQuotes(RateSeries.IRX, null));
  }
}
