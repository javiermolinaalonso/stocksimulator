package com.simulator.api.controllers;

import com.simulator.api.mappers.StrategyMapper;
import com.simulator.api.response.StrategyDto;
import com.simulator.service.StrategyCatalog;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/strategies")
@Tag(name = "Strategies")
public class StrategyController {

  private final StrategyCatalog catalog;

  public StrategyController(StrategyCatalog catalog) {
    this.catalog = catalog;
  }

  @GetMapping
  @Operation(
      operationId = "listStrategies",
      summary = "List available trading strategies with their parameters")
  public List<StrategyDto> findAll() {
    return catalog.descriptors().stream().map(StrategyMapper::toDto).toList();
  }
}
