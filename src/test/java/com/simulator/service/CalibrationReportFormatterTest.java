package com.simulator.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.simulator.domain.calibration.CalibrationResult;
import com.simulator.domain.calibration.ComparisonSummary;
import com.simulator.domain.calibration.ComparisonSummary.Cell;
import com.simulator.domain.calibration.ErrorStats;
import com.simulator.domain.calibration.ExclusionReason;
import com.simulator.domain.calibration.MoneynessBucket;
import com.simulator.domain.calibration.SnapshotStatus;
import com.simulator.domain.calibration.TenorBucket;
import com.simulator.domain.option.EquitySurfaceProfile;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import org.junit.jupiter.api.Test;

class CalibrationReportFormatterTest {

  private static final double DIVIDEND = 0.013;
  private static final double FALLBACK_RATE = 0.04;
  private static final EquitySurfaceProfile BASELINE =
      new EquitySurfaceProfile(0.02, 5.0, 0.0, 0.30, DIVIDEND);
  private static final EquitySurfaceProfile BEST =
      new EquitySurfaceProfile(0.03, 3.0, 0.10, 0.45, DIVIDEND);

  private final CalibrationReportFormatter formatter = new CalibrationReportFormatter();

  private static ErrorStats stats(int count, double bias, double mae) {
    return new ErrorStats(count, bias, mae, 0.0);
  }

  private static ComparisonSummary summary(
      ErrorStats overall,
      String symbol,
      Map<Cell, ErrorStats> cells,
      Map<ExclusionReason, Integer> exclusions,
      Map<SnapshotStatus, Integer> snapshots,
      int withMarketDividend) {
    return new ComparisonSummary(
        overall,
        new TreeMap<>(Map.of(symbol, overall)),
        new TreeMap<>(cells),
        exclusions,
        snapshots,
        withMarketDividend);
  }

  private static CalibrationReport report(
      ComparisonSummary baselineFit,
      ComparisonSummary bestFit,
      ComparisonSummary baselineValidation,
      ComparisonSummary bestValidation) {
    ComparisonSummary flatFit =
        summary(stats(10, 0.0050, 0.0210), "SPY", Map.of(), Map.of(), Map.of(), 0);
    ComparisonSummary flatValidation =
        summary(stats(4, -0.0100, 0.0200), "IWM", Map.of(), Map.of(), Map.of(), 0);
    return new CalibrationReport(
        new CalibrationResult(
            BASELINE, BEST, baselineFit, bestFit, baselineValidation, bestValidation, 4),
        flatFit,
        flatValidation,
        FALLBACK_RATE,
        List.of("SPY"));
  }

  private static CalibrationReport smallReport(int fitWithDividend, int validationWithDividend) {
    Map<Cell, ErrorStats> fitCells =
        Map.of(
            new Cell("SPY", TenorBucket.UP_TO_30_DAYS, MoneynessBucket.AT_THE_MONEY),
            stats(6, 0.0100, 0.0200),
            new Cell("SPY", TenorBucket.DAYS_31_TO_120, MoneynessBucket.PUT_WING),
            stats(4, -0.0050, 0.0150));
    Map<Cell, ErrorStats> validationCells =
        Map.of(
            new Cell("IWM", TenorBucket.OVER_365_DAYS, MoneynessBucket.CALL_WING),
            stats(4, 0.0150, 0.0250));
    Map<ExclusionReason, Integer> fitExclusions = Map.of(ExclusionReason.WIDE_SPREAD, 3);
    Map<SnapshotStatus, Integer> fitSnapshots =
        Map.of(SnapshotStatus.COMPARED, 2, SnapshotStatus.NO_CANDLE_AT_DATE, 1);
    Map<SnapshotStatus, Integer> validationSnapshots = Map.of(SnapshotStatus.COMPARED, 1);
    return report(
        summary(stats(10, 0.0123, 0.0345), "SPY", fitCells, fitExclusions, fitSnapshots, 0),
        summary(
            stats(10, 0.0012, 0.0187),
            "SPY",
            fitCells,
            fitExclusions,
            fitSnapshots,
            fitWithDividend),
        summary(
            stats(4, -0.0211, 0.0300), "IWM", validationCells, Map.of(), validationSnapshots, 0),
        summary(
            stats(4, -0.0040, 0.0150),
            "IWM",
            validationCells,
            Map.of(),
            validationSnapshots,
            validationWithDividend));
  }

  private static CalibrationReport emptyReport() {
    ComparisonSummary empty = summary(ErrorStats.EMPTY, "SPY", Map.of(), Map.of(), Map.of(), 0);
    return report(empty, empty, empty, empty);
  }

  @Test
  void formats_a_small_report_exactly() {
    String expected =
        """
        # Calibración de la superficie de IV

        ## Parámetros

        | Parámetro | Actual | Calibrado |
        | --- | --- | --- |
        | Prima de riesgo de volatilidad | 0.0200 | 0.0300 |
        | Velocidad de reversión κ | 5.0000 | 3.0000 |
        | Skew mínimo | 0.0000 | 0.1000 |
        | Skew máximo | 0.3000 | 0.4500 |
        | Dividendo q por defecto | 0.0130 | 0.0130 |

        Activos de ajuste: SPY. Perfiles evaluados: 4.

        Instantáneas con dividendo de IBKR: 2 de 4

        ## Error de IV (puntos de volatilidad)

        | Conjunto | Parámetros | Contratos | Sesgo medio | MAE |
        | --- | --- | --- | --- | --- |
        | Ajuste | Actual | 10 | +1.23 | 3.45 |
        | Ajuste | Calibrado | 10 | +0.12 | 1.87 |
        | Validación | Actual | 4 | -2.11 | 3.00 |
        | Validación | Calibrado | 4 | -0.40 | 1.50 |
        | Ajuste | Calibrado, tipo plano 4,00 % | 10 | +0.50 | 2.10 |
        | Validación | Calibrado, tipo plano 4,00 % | 4 | -1.00 | 2.00 |

        ## Detalle por activo

        ### SPY (ajuste)

        | Plazo | Moneyness | Contratos | Sesgo medio | MAE |
        | --- | --- | --- | --- | --- |
        | ≤ 30 días | puts OTM | 0 | — | — |
        | ≤ 30 días | ATM | 6 | +1.00 | 2.00 |
        | ≤ 30 días | calls OTM | 0 | — | — |
        | 31-120 días | puts OTM | 4 | -0.50 | 1.50 |
        | 31-120 días | ATM | 0 | — | — |
        | 31-120 días | calls OTM | 0 | — | — |
        | 121-365 días | puts OTM | 0 | — | — |
        | 121-365 días | ATM | 0 | — | — |
        | 121-365 días | calls OTM | 0 | — | — |
        | > 365 días | puts OTM | 0 | — | — |
        | > 365 días | ATM | 0 | — | — |
        | > 365 días | calls OTM | 0 | — | — |

        ### IWM (validación)

        | Plazo | Moneyness | Contratos | Sesgo medio | MAE |
        | --- | --- | --- | --- | --- |
        | ≤ 30 días | puts OTM | 0 | — | — |
        | ≤ 30 días | ATM | 0 | — | — |
        | ≤ 30 días | calls OTM | 0 | — | — |
        | 31-120 días | puts OTM | 0 | — | — |
        | 31-120 días | ATM | 0 | — | — |
        | 31-120 días | calls OTM | 0 | — | — |
        | 121-365 días | puts OTM | 0 | — | — |
        | 121-365 días | ATM | 0 | — | — |
        | 121-365 días | calls OTM | 0 | — | — |
        | > 365 días | puts OTM | 0 | — | — |
        | > 365 días | ATM | 0 | — | — |
        | > 365 días | calls OTM | 4 | +1.50 | 2.50 |

        ## Contratos excluidos

        | Motivo | Contratos |
        | --- | --- |
        | vencido | 0 |
        | bid o ask a cero | 0 |
        | bid mayor que ask | 0 |
        | horquilla por encima del umbral | 3 |
        | fuera de los límites de no arbitraje | 0 |
        | IV fuera del rango del solver | 0 |

        ## Instantáneas

        | Estado | Instantáneas |
        | --- | --- |
        | comparadas | 3 |
        | sin vela en la fecha | 1 |
        | sin 252 sesiones previas | 0 |
        """;

    assertThat(formatter.format(smallReport(1, 1))).isEqualTo(expected);
  }

  @Test
  void same_report_same_bytes() {
    CalibrationReport first = smallReport(1, 1);
    CalibrationReport second = smallReport(1, 1);

    assertThat(second).isEqualTo(first);
    assertThat(formatter.format(first)).isEqualTo(formatter.format(first));
    assertThat(new CalibrationReportFormatter().format(second)).isEqualTo(formatter.format(first));
  }

  @Test
  void lists_every_exclusion_reason() {
    String text = formatter.format(smallReport(1, 1));

    for (ExclusionReason reason : ExclusionReason.values()) {
      int expected = reason == ExclusionReason.WIDE_SPREAD ? 3 : 0;
      assertThat(text).contains("| " + reason.label() + " | " + expected + " |");
    }
  }

  @Test
  void shows_current_and_calibrated_errors_for_fit_and_validation() {
    String text = formatter.format(smallReport(1, 1));

    assertThat(text)
        .contains("| Ajuste | Actual | 10 | +1.23 | 3.45 |")
        .contains("| Ajuste | Calibrado | 10 | +0.12 | 1.87 |")
        .contains("| Validación | Actual | 4 | -2.11 | 3.00 |")
        .contains("| Validación | Calibrado | 4 | -0.40 | 1.50 |")
        .contains("| Ajuste | Calibrado, tipo plano 4,00 % | 10 | +0.50 | 2.10 |")
        .contains("| Validación | Calibrado, tipo plano 4,00 % | 4 | -1.00 | 2.00 |");
  }

  @Test
  void reports_how_many_snapshots_used_the_market_dividend() {
    ComparisonSummary fit =
        summary(
            stats(2, 0.01, 0.02), "SPY", Map.of(), Map.of(), Map.of(SnapshotStatus.COMPARED, 2), 1);
    ComparisonSummary validation =
        summary(
            stats(1, 0.01, 0.02), "IWM", Map.of(), Map.of(), Map.of(SnapshotStatus.COMPARED, 1), 1);

    String text = formatter.format(report(fit, fit, validation, validation));

    assertThat(text).contains("Instantáneas con dividendo de IBKR: 2 de 3");
  }

  @Test
  void empty_cells_show_a_dash() {
    String text = formatter.format(emptyReport());

    assertThat(text)
        .contains("| Ajuste | Actual | 0 | — | — |")
        .contains("| Validación | Calibrado | 0 | — | — |")
        .contains("| ≤ 30 días | puts OTM | 0 | — | — |");
  }

  @Test
  void does_not_depend_on_the_default_locale() {
    Locale previous = Locale.getDefault();
    String reference = formatter.format(smallReport(1, 1));
    try {
      Locale.setDefault(Locale.forLanguageTag("es-ES"));

      assertThat(formatter.format(smallReport(1, 1))).isEqualTo(reference);
    } finally {
      Locale.setDefault(previous);
    }
  }
}
