package com.simulator.api.response;

import io.swagger.v3.oas.annotations.media.Schema;

public record MarketDataDto(
    @Schema(description = "Symbol as Twelve Data knows it", example = "AAPL") String symbol,
    @Schema(
            description = "Instrument name; Twelve Data does not provide it, so it is the symbol",
            example = "AAPL")
        String name,
    @Schema(
            description = "Trading currency as reported by the source; may be null",
            example = "USD",
            types = {"string", "null"})
        String currency,
    @Schema(
            description =
                "Annualized return of the period as a fraction (0.18 is 18%); null with fewer than"
                    + " 2 sessions or when the value overflows",
            types = {"number", "null"})
        Double annualizedReturn,
    @Schema(
            description =
                "Realized annualized volatility as a fraction (0.25 is 25%); null with fewer than"
                    + " 3 sessions",
            types = {"number", "null"})
        Double annualizedVolatility) {}
