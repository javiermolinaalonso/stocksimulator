package com.simulator.api.controllers;

import com.simulator.api.mappers.PriceModelMapper;
import com.simulator.api.response.PriceModelDto;
import com.simulator.domain.engine.AssetProfiles;
import com.simulator.domain.engine.PriceModels;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/price-models")
@Tag(name = "Price models")
public class PriceModelController {

  private final PriceModels models;

  private final AssetProfiles profiles;

  public PriceModelController(PriceModels models, AssetProfiles profiles) {
    this.models = models;
    this.profiles = profiles;
  }

  @GetMapping
  @Operation(
      operationId = "listPriceModels",
      summary = "List available price models with their parameters")
  public List<PriceModelDto> findAll() {
    return models.descriptors().stream()
        .map(descriptor -> PriceModelMapper.toDto(models.find(descriptor.id()), profiles))
        .toList();
  }
}
