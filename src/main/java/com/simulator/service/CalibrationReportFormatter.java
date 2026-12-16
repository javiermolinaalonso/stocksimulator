package com.simulator.service;

import com.simulator.domain.calibration.CalibrationResult;
import com.simulator.domain.calibration.ComparisonSummary;
import com.simulator.domain.calibration.ComparisonSummary.Cell;
import com.simulator.domain.calibration.ErrorStats;
import com.simulator.domain.calibration.ExclusionReason;
import com.simulator.domain.calibration.MoneynessBucket;
import com.simulator.domain.calibration.SnapshotStatus;
import com.simulator.domain.calibration.TenorBucket;
import com.simulator.domain.option.CandleVolatility;
import com.simulator.domain.option.EquitySurfaceProfile;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.ToDoubleFunction;

public final class CalibrationReportFormatter {

  private static final String EMPTY_CELL = "—";
  private static final double POINTS_PER_UNIT = 100.0;

  public String format(CalibrationReport report) {
    CalibrationResult result = report.result();
    // Cada bloque termina en salto de línea y se unen con otro: una línea en blanco entre bloques y
    // salto final único.
    List<String> blocks = new ArrayList<>();
    blocks.add("# Calibración de la superficie de IV\n");
    blocks.add("## Parámetros\n");
    blocks.add(parameters(result.baseline(), result.best()));
    blocks.add(
        String.format(
            Locale.ROOT,
            "Activos de ajuste: %s. Perfiles evaluados: %d.\n",
            String.join(", ", report.fitSymbols()),
            result.evaluatedProfiles()));
    blocks.add(marketDividend(result.bestFit(), result.bestValidation()));
    blocks.add("## Error de IV (puntos de volatilidad)\n");
    blocks.add(errors(report));
    blocks.add("## Detalle por activo\n");
    detail(blocks, "ajuste", result.bestFit());
    detail(blocks, "validación", result.bestValidation());
    blocks.add("## Contratos excluidos\n");
    blocks.add(exclusions(result.bestFit(), result.bestValidation()));
    blocks.add("## Instantáneas\n");
    blocks.add(snapshots(result.bestFit(), result.bestValidation()));
    return String.join("\n", blocks);
  }

  private static String parameters(EquitySurfaceProfile current, EquitySurfaceProfile calibrated) {
    return table(
        List.of("Parámetro", "Actual", "Calibrado"),
        List.of(
            parameterRow(
                "Prima de riesgo de volatilidad",
                current,
                calibrated,
                EquitySurfaceProfile::volatilityRiskPremium),
            parameterRow(
                "Velocidad de reversión κ",
                current,
                calibrated,
                EquitySurfaceProfile::meanReversionSpeed),
            parameterRow("Skew mínimo", current, calibrated, EquitySurfaceProfile::minSkew),
            parameterRow("Skew máximo", current, calibrated, EquitySurfaceProfile::maxSkew),
            // q no se calibra: sale del mercado, así que ambas columnas llevan el valor por
            // defecto.
            parameterRow(
                "Dividendo q por defecto", current, current, EquitySurfaceProfile::dividendYield)));
  }

  private static List<String> parameterRow(
      String name,
      EquitySurfaceProfile current,
      EquitySurfaceProfile calibrated,
      ToDoubleFunction<EquitySurfaceProfile> parameter) {
    return List.of(
        name,
        String.format(Locale.ROOT, "%.4f", parameter.applyAsDouble(current)),
        String.format(Locale.ROOT, "%.4f", parameter.applyAsDouble(calibrated)));
  }

  private static String marketDividend(ComparisonSummary fit, ComparisonSummary validation) {
    int total = total(fit) + total(validation);
    return String.format(
        Locale.ROOT,
        "Instantáneas con dividendo de IBKR: %d de %d\n",
        fit.snapshotsWithMarketDividend() + validation.snapshotsWithMarketDividend(),
        total);
  }

  private static String errors(CalibrationReport report) {
    CalibrationResult result = report.result();
    // El tipo plano de reserva se escribe con coma literal: es el formato del informe, no el del
    // entorno.
    String flatRate =
        "Calibrado, tipo plano "
            + String.format(Locale.ROOT, "%.2f", report.fallbackRate() * POINTS_PER_UNIT)
                .replace('.', ',')
            + " %";
    return table(
        List.of("Conjunto", "Parámetros", "Contratos", "Sesgo medio", "MAE"),
        List.of(
            errorRow("Ajuste", "Actual", result.baselineFit().overall()),
            errorRow("Ajuste", "Calibrado", result.bestFit().overall()),
            errorRow("Validación", "Actual", result.baselineValidation().overall()),
            errorRow("Validación", "Calibrado", result.bestValidation().overall()),
            errorRow("Ajuste", flatRate, report.flatRateFit().overall()),
            errorRow("Validación", flatRate, report.flatRateValidation().overall())));
  }

  private static List<String> errorRow(String set, String parameters, ErrorStats stats) {
    List<String> row = new ArrayList<>(List.of(set, parameters));
    row.addAll(statsColumns(stats));
    return row;
  }

  private static List<String> statsColumns(ErrorStats stats) {
    if (stats.count() == 0) {
      return List.of("0", EMPTY_CELL, EMPTY_CELL);
    }
    return List.of(
        Integer.toString(stats.count()),
        String.format(Locale.ROOT, "%+.2f", stats.meanBias() * POINTS_PER_UNIT),
        String.format(Locale.ROOT, "%.2f", stats.meanAbsoluteError() * POINTS_PER_UNIT));
  }

  private static void detail(List<String> blocks, String set, ComparisonSummary summary) {
    for (String symbol : summary.bySymbol().keySet()) {
      blocks.add("### %s (%s)\n".formatted(symbol, set));
      List<List<String>> rows = new ArrayList<>();
      for (TenorBucket tenor : TenorBucket.values()) {
        for (MoneynessBucket moneyness : MoneynessBucket.values()) {
          ErrorStats stats =
              summary.cells().getOrDefault(new Cell(symbol, tenor, moneyness), ErrorStats.EMPTY);
          List<String> row = new ArrayList<>(List.of(tenor.label(), moneyness.label()));
          row.addAll(statsColumns(stats));
          rows.add(row);
        }
      }
      blocks.add(table(List.of("Plazo", "Moneyness", "Contratos", "Sesgo medio", "MAE"), rows));
    }
  }

  private static String exclusions(ComparisonSummary fit, ComparisonSummary validation) {
    List<List<String>> rows = new ArrayList<>();
    for (ExclusionReason reason : ExclusionReason.values()) {
      rows.add(
          List.of(reason.label(), combined(fit.exclusions(), validation.exclusions(), reason)));
    }
    return table(List.of("Motivo", "Contratos"), rows);
  }

  private static String snapshots(ComparisonSummary fit, ComparisonSummary validation) {
    List<List<String>> rows = new ArrayList<>();
    for (SnapshotStatus status : SnapshotStatus.values()) {
      rows.add(List.of(label(status), combined(fit.snapshots(), validation.snapshots(), status)));
    }
    return table(List.of("Estado", "Instantáneas"), rows);
  }

  // Un resumen construido a mano puede no traer todas las claves: la ausencia cuenta como 0.
  private static <K> String combined(Map<K, Integer> fit, Map<K, Integer> validation, K key) {
    return Integer.toString(fit.getOrDefault(key, 0) + validation.getOrDefault(key, 0));
  }

  private static String label(SnapshotStatus status) {
    return switch (status) {
      case COMPARED -> "comparadas";
      case NO_CANDLE_AT_DATE -> "sin vela en la fecha";
      case INSUFFICIENT_HISTORY -> "sin " + CandleVolatility.HISTORY_SESSIONS + " sesiones previas";
    };
  }

  private static int total(ComparisonSummary summary) {
    return summary.snapshots().values().stream().mapToInt(Integer::intValue).sum();
  }

  private static String table(List<String> header, List<List<String>> rows) {
    StringBuilder out = new StringBuilder();
    appendRow(out, header);
    appendRow(out, header.stream().map(column -> "---").toList());
    rows.forEach(row -> appendRow(out, row));
    return out.toString();
  }

  private static void appendRow(StringBuilder out, List<String> cells) {
    out.append("| ").append(String.join(" | ", cells)).append(" |\n");
  }
}
