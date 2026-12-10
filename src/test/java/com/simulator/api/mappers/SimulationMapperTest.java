package com.simulator.api.mappers;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

import com.simulator.api.request.PriceModelRequestDto;
import com.simulator.api.request.SimulationRequestDto;
import com.simulator.api.response.AssetSourceDto;
import com.simulator.api.response.CandleDto;
import com.simulator.api.response.MarketDataDto;
import com.simulator.api.response.ModelParameterValueDto;
import com.simulator.api.response.SimulationResponseDto;
import com.simulator.api.response.SimulationSummaryDto;
import com.simulator.domain.engine.PriceModels;
import com.simulator.domain.engine.UnknownPriceModelException;
import com.simulator.domain.model.AssetOrigin;
import com.simulator.domain.model.Candle;
import com.simulator.domain.model.SimulatedPath;
import com.simulator.domain.model.SimulationConfig;
import com.simulator.domain.model.SimulationResult;
import com.simulator.support.TestMarketData;
import com.simulator.support.TestSimulations;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class SimulationMapperTest {

  private static final LocalDate DATE = LocalDate.of(2026, 1, 5);
  private static final PriceModels MODELS = PriceModels.standard();
  private static final Map<String, String> PARAMETERS =
      Map.of("annualDrift", "0.08", "annualVolatility", "0.25");
  private static final PriceModelRequestDto GBM = new PriceModelRequestDto("gbm", PARAMETERS);

  @Test
  void maps_the_request_to_a_domain_config() {
    SimulationRequestDto request =
        new SimulationRequestDto("ACME", LocalDate.of(2026, 1, 2), 10, 2, 7L, 100.0, GBM);

    SimulationConfig config = SimulationMapper.toConfig(request, MODELS);

    assertThat(config.ticker()).isEqualTo("ACME");
    assertThat(config.startDate()).isEqualTo("2026-01-02");
    assertThat(config.days()).isEqualTo(10);
    assertThat(config.paths()).isEqualTo(2);
    assertThat(config.seed()).isEqualTo(7L);
    assertThat(config.initialPrice()).isEqualTo(100.0);
    assertThat(config.model()).isEqualTo(MODELS.settings("gbm", PARAMETERS));
  }

  @Test
  void a_model_without_parameters_gets_the_defaults() {
    SimulationRequestDto request =
        new SimulationRequestDto(
            "ACME",
            LocalDate.of(2026, 1, 2),
            10,
            2,
            7L,
            100.0,
            new PriceModelRequestDto("gbm", null));

    assertThat(SimulationMapper.toConfig(request, MODELS).model())
        .isEqualTo(MODELS.settings("gbm", Map.of()));
  }

  @Test
  void a_missing_model_uses_the_default_model() {
    SimulationRequestDto request =
        new SimulationRequestDto("ACME", LocalDate.of(2026, 1, 2), 10, 2, 7L, 100.0, null);

    assertThat(SimulationMapper.toConfig(request, MODELS).model())
        .isEqualTo(MODELS.defaultSettings());
  }

  @Test
  void an_unknown_model_is_rejected() {
    SimulationRequestDto request =
        new SimulationRequestDto(
            "ACME",
            LocalDate.of(2026, 1, 2),
            10,
            2,
            7L,
            100.0,
            new PriceModelRequestDto("foo", null));

    assertThatThrownBy(() -> SimulationMapper.toConfig(request, MODELS))
        .isInstanceOf(UnknownPriceModelException.class);
  }

  @Test
  void defaults_a_missing_seed_to_zero() {
    SimulationRequestDto request =
        new SimulationRequestDto("ACME", LocalDate.of(2026, 1, 2), 10, 2, null, 100.0, GBM);

    assertThat(SimulationMapper.toConfig(request, MODELS).seed()).isZero();
  }

  @Test
  void defaults_to_one_trading_year_and_one_path() {
    SimulationRequestDto request =
        new SimulationRequestDto("ACME", LocalDate.of(2026, 1, 2), null, null, null, 100.0, GBM);

    SimulationConfig config = SimulationMapper.toConfig(request, MODELS);

    assertThat(config.days()).isEqualTo(252);
    assertThat(config.paths()).isEqualTo(1);
  }

  @Test
  void summarizes_a_simulation() {
    SimulationConfig config =
        new SimulationConfig(
            "ACME", LocalDate.of(2026, 1, 2), 2, 1, 7L, 100.0, TestSimulations.gbm(0.08, 0.25));
    Candle first = new Candle(DATE, 100.0, 105.0, 95.0, 100.0, 1_000L);
    Candle last = new Candle(DATE.plusDays(1), 110.0, 115.0, 105.0, 110.0, 2_000L);
    SimulationResult result =
        new SimulationResult(
            TestSimulations.ID, config, List.of(new SimulatedPath(0, List.of(first, last))));

    SimulationSummaryDto summary = SimulationMapper.toSummary(result);

    assertThat(summary.id()).isEqualTo(TestSimulations.ID);
    assertThat(summary.ticker()).isEqualTo("ACME");
    assertThat(summary.firstDate()).isEqualTo(DATE);
    assertThat(summary.lastDate()).isEqualTo(DATE.plusDays(1));
    assertThat(summary.days()).isEqualTo(2);
    assertThat(summary.firstClose()).isEqualTo(100.0);
    assertThat(summary.lastClose()).isEqualTo(110.0);
    assertThat(summary.changePercent()).isEqualTo(10.0);
  }

  @Test
  void maps_the_result_and_rounds_prices_to_four_decimals() {
    SimulationConfig config =
        new SimulationConfig(
            "ACME", LocalDate.of(2026, 1, 2), 1, 1, 7L, 100.0, TestSimulations.gbm(0.08, 0.25));
    Candle candle = new Candle(DATE, 100.123456, 101.987654, 99.111111, 100.555555, 1_000L);
    SimulationResult result =
        new SimulationResult(
            TestSimulations.ID, config, List.of(new SimulatedPath(0, List.of(candle))));

    SimulationResponseDto response = SimulationMapper.toResponse(result, MODELS);

    assertThat(response.id()).isEqualTo(TestSimulations.ID);
    assertThat(response.ticker()).isEqualTo("ACME");
    assertThat(response.pathCount()).isEqualTo(1);
    assertThat(response.paths()).hasSize(1);
    assertThat(response.paths().getFirst().index()).isZero();
    assertThat(response.paths().getFirst().candles())
        .containsExactly(new CandleDto(DATE, 100.1235, 101.9877, 99.1111, 100.5556, 1_000L));
  }

  @Test
  void summary_reports_simulated_source() {
    SimulationSummaryDto summary = SimulationMapper.toSummary(generated());

    assertThat(summary.source()).isEqualTo(AssetSourceDto.SIMULATED);
  }

  @Test
  void summary_reports_twelve_data_source() {
    SimulationSummaryDto summary =
        SimulationMapper.toSummary(TestMarketData.imported(TestSimulations.ID, "AAPL"));

    assertThat(summary.source()).isEqualTo(AssetSourceDto.TWELVE_DATA);
  }

  @Test
  void response_of_a_generated_asset_has_no_market_block() {
    SimulationResponseDto response = SimulationMapper.toResponse(generated(), MODELS);

    assertThat(response.source()).isEqualTo(AssetSourceDto.SIMULATED);
    assertThat(response.market()).isNull();
  }

  @Test
  void response_of_a_generated_asset_carries_the_model_of_its_config() {
    SimulationResult result = generated();

    SimulationResponseDto response = SimulationMapper.toResponse(result, MODELS);

    assertThat(response.model())
        .isEqualTo(PriceModelMapper.toGenerationModel(result.config().model(), MODELS));
    assertThat(response.model().id()).isEqualTo("gbm");
    assertThat(response.model().referenceVolatility()).isEqualTo(0.25);
    assertThat(response.model().parameters())
        .extracting(ModelParameterValueDto::value)
        .containsExactly("0.08", "0.25");
  }

  @Test
  void response_of_an_imported_asset_has_no_model() {
    SimulationResponseDto response =
        SimulationMapper.toResponse(TestMarketData.imported(TestSimulations.ID, "AAPL"), MODELS);

    assertThat(response.model()).isNull();
  }

  @Test
  void response_of_an_imported_asset_has_market_data() {
    SimulationResponseDto response =
        SimulationMapper.toResponse(TestMarketData.imported(TestSimulations.ID, "AAPL"), MODELS);

    assertThat(response.source()).isEqualTo(AssetSourceDto.TWELVE_DATA);
    MarketDataDto market = response.market();
    assertThat(market.symbol()).isEqualTo("AAPL");
    assertThat(market.name()).isEqualTo(TestMarketData.NAME);
    assertThat(market.currency()).isEqualTo(TestMarketData.CURRENCY);
    assertThat(market.annualizedReturn())
        .isCloseTo(TestMarketData.AAPL_ANNUALIZED_RETURN, within(TestMarketData.RETURN_TOLERANCE));
    assertThat(market.annualizedVolatility())
        .isCloseTo(
            TestMarketData.AAPL_ANNUALIZED_VOLATILITY, within(TestMarketData.VOLATILITY_TOLERANCE));
  }

  @Test
  void market_metrics_are_null_with_a_single_session() {
    MarketDataDto market = importedMarket(1);

    assertThat(market.annualizedReturn()).isNull();
    assertThat(market.annualizedVolatility()).isNull();
  }

  @Test
  void market_volatility_is_null_with_two_sessions() {
    MarketDataDto market = importedMarket(2);

    assertThat(market.annualizedReturn()).isNotNull();
    assertThat(market.annualizedVolatility()).isNull();
  }

  @Test
  void missing_currency_is_null() {
    SimulationResult imported = TestMarketData.imported(TestSimulations.ID, "AAPL");
    SimulationResult withoutCurrency =
        new SimulationResult(
            imported.id(),
            imported.config(),
            imported.paths(),
            new AssetOrigin.Imported("AAPL", TestMarketData.NAME, null));

    MarketDataDto market = SimulationMapper.toResponse(withoutCurrency, MODELS).market();

    assertThat(market.currency()).isNull();
    assertThat(market.symbol()).isEqualTo("AAPL");
  }

  private static SimulationResult generated() {
    SimulationConfig config =
        new SimulationConfig(
            "ACME", LocalDate.of(2026, 1, 2), 1, 1, 7L, 100.0, TestSimulations.gbm(0.08, 0.25));
    Candle candle = new Candle(DATE, 100.0, 105.0, 95.0, 100.0, 1_000L);
    return new SimulationResult(
        TestSimulations.ID, config, List.of(new SimulatedPath(0, List.of(candle))));
  }

  private static MarketDataDto importedMarket(int sessions) {
    List<Candle> candles = TestMarketData.AAPL_CANDLES.subList(0, sessions);
    return SimulationMapper.toResponse(
            TestMarketData.imported(TestSimulations.ID, "AAPL", candles), MODELS)
        .market();
  }
}
