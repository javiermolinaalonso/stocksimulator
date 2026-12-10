package com.simulator.api.mappers;

import com.simulator.api.request.PriceModelRequestDto;
import com.simulator.api.request.SimulationRequestDto;
import com.simulator.api.response.AssetSourceDto;
import com.simulator.api.response.CandleDto;
import com.simulator.api.response.GenerationModelDto;
import com.simulator.api.response.MarketDataDto;
import com.simulator.api.response.PathDto;
import com.simulator.api.response.SimulationResponseDto;
import com.simulator.api.response.SimulationSummaryDto;
import com.simulator.domain.engine.PriceModels;
import com.simulator.domain.model.AssetOrigin;
import com.simulator.domain.model.Candle;
import com.simulator.domain.model.PriceModelSettings;
import com.simulator.domain.model.SimulatedPath;
import com.simulator.domain.model.SimulationConfig;
import com.simulator.domain.model.SimulationResult;
import com.simulator.domain.statistics.RealizedStatistics;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.Map;

public final class SimulationMapper {

  public static final int DEFAULT_DAYS = 252;
  public static final int DEFAULT_PATHS = 1;

  private static final int PRICE_SCALE = 4;
  private static final int PERCENT_SCALE = 2;

  private SimulationMapper() {}

  public static SimulationConfig toConfig(SimulationRequestDto request, PriceModels models) {
    return new SimulationConfig(
        request.ticker(),
        request.startDate(),
        request.days() == null ? DEFAULT_DAYS : request.days(),
        request.paths() == null ? DEFAULT_PATHS : request.paths(),
        request.seed() == null ? 0L : request.seed(),
        request.initialPrice(),
        request.model() == null ? models.defaultSettings() : toSettings(request.model(), models));
  }

  static PriceModelSettings toSettings(PriceModelRequestDto model, PriceModels models) {
    return models.settings(
        model.modelId(), model.parameters() == null ? Map.of() : model.parameters());
  }

  public static SimulationResponseDto toResponse(SimulationResult result, PriceModels models) {
    SimulationConfig config = result.config();
    return new SimulationResponseDto(
        result.id(),
        config.ticker(),
        sourceOf(result.origin()),
        marketOf(result),
        config.startDate(),
        config.days(),
        config.paths(),
        config.seed(),
        config.initialPrice(),
        modelOf(result, models),
        result.paths().stream().map(SimulationMapper::toPath).toList());
  }

  private static GenerationModelDto modelOf(SimulationResult result, PriceModels models) {
    return result.origin() instanceof AssetOrigin.Imported
        ? null
        : PriceModelMapper.toGenerationModel(result.config().model(), models);
  }

  public static SimulationSummaryDto toSummary(SimulationResult result) {
    List<Candle> candles = result.paths().getFirst().candles();
    Candle first = candles.getFirst();
    Candle last = candles.getLast();
    double changePercent = (last.close() / first.close() - 1) * 100;
    return new SimulationSummaryDto(
        result.id(),
        result.config().ticker(),
        first.date(),
        last.date(),
        candles.size(),
        round(first.close(), PRICE_SCALE),
        round(last.close(), PRICE_SCALE),
        round(changePercent, PERCENT_SCALE),
        sourceOf(result.origin()));
  }

  static AssetSourceDto sourceOf(AssetOrigin origin) {
    return switch (origin) {
      case AssetOrigin.Simulated simulated -> AssetSourceDto.SIMULATED;
      case AssetOrigin.Imported imported -> AssetSourceDto.TWELVE_DATA;
    };
  }

  private static MarketDataDto marketOf(SimulationResult result) {
    if (!(result.origin() instanceof AssetOrigin.Imported imported)) {
      return null;
    }
    List<Candle> candles = result.paths().getFirst().candles();
    return new MarketDataDto(
        imported.symbol(),
        imported.name(),
        imported.currency(),
        RealizedStatistics.annualizedReturn(candles).stream().boxed().findFirst().orElse(null),
        RealizedStatistics.annualizedVolatility(candles).stream().boxed().findFirst().orElse(null));
  }

  private static PathDto toPath(SimulatedPath path) {
    return new PathDto(
        path.index(), path.candles().stream().map(SimulationMapper::toCandle).toList());
  }

  static CandleDto toCandle(Candle candle) {
    return new CandleDto(
        candle.date(),
        round(candle.open(), PRICE_SCALE),
        round(candle.high(), PRICE_SCALE),
        round(candle.low(), PRICE_SCALE),
        round(candle.close(), PRICE_SCALE),
        candle.volume());
  }

  private static double round(double value, int scale) {
    return BigDecimal.valueOf(value).setScale(scale, RoundingMode.HALF_UP).doubleValue();
  }
}
