package com.simulator.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import com.simulator.domain.model.PriceModelSettings;
import com.simulator.domain.model.SimulatedPath;
import com.simulator.domain.model.SimulationResult;
import com.simulator.domain.option.EquitySurfaceProfile;
import com.simulator.domain.option.OptionChain;
import com.simulator.domain.option.OptionChains;
import com.simulator.domain.option.OptionQuote;
import com.simulator.domain.rates.RateCurve;
import com.simulator.service.OptionChainReport;
import com.simulator.service.OptionChainService;
import com.simulator.service.RateCurveService;
import com.simulator.service.SimulationService;
import com.simulator.service.properties.OptionSurfaceProperties;
import com.simulator.support.TestOptionSeries;
import com.simulator.support.TestSimulations;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

// Base propia: ninguna curva de tipos guardada debe alterar las cadenas de este test.
@SpringBootTest(
    properties = "simulator.database.file=target/test-data/calibrated-surface-${random.uuid}.db")
class CalibratedSurfaceTest {

  static final EquitySurfaceProfile CALIBRATED_PROFILE =
      new EquitySurfaceProfile(0.0, 40.0, 0.30, 0.30, 0.0);

  private static final int DAYS = 450;
  private static final double MIN_IV = 0.05;
  private static final double MAX_IV = 3.0;

  @Autowired private OptionSurfaceProperties surface;
  @Autowired private SimulationService simulations;
  @Autowired private OptionChainService service;
  @Autowired private OptionChains chains;
  @Autowired private RateCurveService rates;

  static Stream<Arguments> modelsAndSessions() {
    PriceModelSettings gbm = TestSimulations.gbm(0.08, 0.25);
    PriceModelSettings gjr = TestSimulations.gjr(Map.of());
    return Stream.of(gbm, gjr)
        .flatMap(model -> Stream.of(260, 400).map(session -> Arguments.of(model, session)));
  }

  @Test
  void application_uses_the_calibrated_profile() {
    assertThat(surface.profile()).isEqualTo(CALIBRATED_PROFILE);
  }

  @ParameterizedTest
  @MethodSource("modelsAndSessions")
  void chain_invariants_hold_with_the_calibrated_profile(PriceModelSettings model, int session) {
    SimulationResult simulation = simulations.simulate(TestSimulations.config(1, DAYS, model));
    LocalDate date = simulation.paths().getFirst().candles().get(session).date();

    OptionChain chain = service.chain(simulation.id(), 0, date).chain();

    double dividend = surface.profile().dividendYield();
    RateCurve curve = rates.at(date);
    assertThat(chain.expiries()).isNotEmpty();
    for (var expiry : chain.expiries()) {
      if (expiry.years() <= 0) {
        continue;
      }
      double forward = chain.spot() * Math.exp(-dividend * expiry.years());
      double discount = Math.exp(-curve.rate(expiry.years()) * expiry.years());
      assertThat(expiry.strikes()).isNotEmpty();
      for (var strike : expiry.strikes()) {
        assertThat(strike.call().mid() - strike.put().mid())
            .as("parity %s K=%s", expiry.expiry(), strike.strike())
            .isCloseTo(forward - strike.strike() * discount, within(1e-8 * chain.spot()));
        for (OptionQuote quote : List.of(strike.call(), strike.put())) {
          assertThat(quote.bid()).isLessThanOrEqualTo(quote.mid());
          assertThat(quote.mid()).isLessThanOrEqualTo(quote.ask());
          assertThat(quote.impliedVolatility())
              .as("iv %s K=%s", expiry.expiry(), strike.strike())
              .isBetween(MIN_IV, MAX_IV);
        }
      }
    }
  }

  @Test
  void chain_is_deterministic() {
    SimulationResult simulation = simulations.simulate(TestSimulations.config(1, DAYS));
    LocalDate date = simulation.paths().getFirst().candles().get(260).date();

    OptionChainReport first = service.chain(simulation.id(), 0, date);
    OptionChainReport second = service.chain(simulation.id(), 0, date);

    assertThat(second).isEqualTo(first);
  }

  @Test
  void chain_does_not_depend_on_model_or_seed() {
    SimulationResult simulation = simulations.simulate(TestSimulations.config(1, DAYS));
    SimulatedPath path = simulation.paths().getFirst();
    RateCurve flat = RateCurve.flat(0.04);
    UUID otherId = new UUID(5, 9);

    OptionChain reference = chains.at(simulation.id(), path, 260, flat, List.of());
    OptionChain otherAsset = chains.at(otherId, path, 260, flat, List.of());

    assertThat(TestOptionSeries.valuationOnly(otherAsset))
        .isEqualTo(TestOptionSeries.valuationOnly(reference));
  }
}
