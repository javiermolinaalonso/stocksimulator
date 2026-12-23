package com.simulator.config;

import com.simulator.domain.indicator.HighestCloseCalculator;
import com.simulator.domain.indicator.MovingAverageCalculator;
import com.simulator.domain.indicator.PriceChannelCalculator;
import com.simulator.domain.strategy.TradingStrategy;
import com.simulator.domain.strategy.buythedip.BuyTheDipStrategy;
import com.simulator.domain.strategy.donchian.DonchianBreakoutStrategy;
import com.simulator.domain.strategy.movingaverage.MovingAverageCrossoverStrategy;
import com.simulator.domain.strategy.weekday.WeekdayStrategy;
import com.simulator.service.BacktestService;
import com.simulator.service.SimulationService;
import com.simulator.service.StrategyCatalog;
import com.simulator.service.indicators.Ta4jHighestCloseCalculator;
import com.simulator.service.indicators.Ta4jMovingAverageCalculator;
import com.simulator.service.indicators.Ta4jPriceChannelCalculator;
import java.util.List;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class StrategyWiring {

  @Bean
  MovingAverageCalculator movingAverageCalculator() {
    return new Ta4jMovingAverageCalculator();
  }

  @Bean
  MovingAverageCrossoverStrategy movingAverageCrossoverStrategy(
      MovingAverageCalculator calculator) {
    return new MovingAverageCrossoverStrategy(calculator);
  }

  @Bean
  PriceChannelCalculator priceChannelCalculator() {
    return new Ta4jPriceChannelCalculator();
  }

  @Bean
  DonchianBreakoutStrategy donchianBreakoutStrategy(PriceChannelCalculator calculator) {
    return new DonchianBreakoutStrategy(calculator);
  }

  @Bean
  HighestCloseCalculator highestCloseCalculator() {
    return new Ta4jHighestCloseCalculator();
  }

  @Bean
  BuyTheDipStrategy buyTheDipStrategy(HighestCloseCalculator calculator) {
    return new BuyTheDipStrategy(calculator);
  }

  @Bean
  WeekdayStrategy weekdayStrategy() {
    return new WeekdayStrategy();
  }

  @Bean
  StrategyCatalog strategyCatalog(List<TradingStrategy> strategies) {
    return new StrategyCatalog(strategies);
  }

  @Bean
  BacktestService backtestService(SimulationService simulations, StrategyCatalog catalog) {
    return new BacktestService(simulations, catalog);
  }
}
