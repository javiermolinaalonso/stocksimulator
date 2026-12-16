package com.simulator.domain.calibration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import com.simulator.domain.calibration.ComparisonSummary.Cell;
import com.simulator.domain.option.OptionType;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import org.junit.jupiter.api.Test;

class ComparisonSummaryTest {

  private static final double TOLERANCE = 1e-12;
  private static final double MARKET_VOLATILITY = 0.25;
  private static final LocalDate DATE = LocalDate.of(2026, 3, 2);

  private static ContractComparison comparison(
      OptionType type,
      double strike,
      TenorBucket tenor,
      MoneynessBucket moneyness,
      double difference,
      double vega) {
    PreparedContract contract =
        new PreparedContract(
            type,
            strike,
            DATE.plusDays(30),
            30,
            30 / 365.0,
            tenor,
            moneyness,
            MARKET_VOLATILITY,
            vega);
    return new ContractComparison(contract, MARKET_VOLATILITY + difference);
  }

  private static ContractComparison atTheMoney(double strike, double difference) {
    return comparison(
        OptionType.CALL,
        strike,
        TenorBucket.UP_TO_30_DAYS,
        MoneynessBucket.AT_THE_MONEY,
        difference,
        1.0);
  }

  private static SnapshotComparison snapshot(
      String symbol,
      LocalDate date,
      SnapshotStatus status,
      boolean marketDividend,
      List<ContractComparison> contracts,
      Map<ExclusionReason, Integer> exclusions) {
    return new SnapshotComparison(
        symbol, date, status, 0.01, marketDividend, contracts, exclusions);
  }

  private static SnapshotComparison compared(String symbol, ContractComparison... contracts) {
    return snapshot(symbol, DATE, SnapshotStatus.COMPARED, true, List.of(contracts), Map.of());
  }

  private static SnapshotComparison withExclusions(Map<ExclusionReason, Integer> exclusions) {
    return snapshot(
        "SPY", DATE, SnapshotStatus.COMPARED, true, List.of(atTheMoney(100, 0.01)), exclusions);
  }

  @Test
  void groups_by_symbol_tenor_and_moneyness() {
    ContractComparison spyAtm = atTheMoney(100, 0.02);
    ContractComparison spyAtmOther = atTheMoney(101, 0.04);
    ContractComparison spyPut =
        comparison(
            OptionType.PUT, 90, TenorBucket.DAYS_31_TO_120, MoneynessBucket.PUT_WING, -0.01, 1.0);
    ContractComparison xlfCall =
        comparison(
            OptionType.CALL, 50, TenorBucket.DAYS_121_TO_365, MoneynessBucket.CALL_WING, 0.03, 1.0);

    ComparisonSummary summary =
        ComparisonSummary.of(
            List.of(compared("SPY", spyAtm, spyAtmOther, spyPut), compared("XLF", xlfCall)));

    Cell spyAtmCell = new Cell("SPY", TenorBucket.UP_TO_30_DAYS, MoneynessBucket.AT_THE_MONEY);
    Cell spyPutCell = new Cell("SPY", TenorBucket.DAYS_31_TO_120, MoneynessBucket.PUT_WING);
    Cell xlfCell = new Cell("XLF", TenorBucket.DAYS_121_TO_365, MoneynessBucket.CALL_WING);
    assertThat(summary.cells()).containsOnlyKeys(spyAtmCell, spyPutCell, xlfCell);
    assertThat(summary.cells().get(spyAtmCell).count()).isEqualTo(2);
    assertThat(summary.cells().get(spyAtmCell).meanBias()).isCloseTo(0.03, within(TOLERANCE));
    assertThat(summary.cells().get(spyPutCell).count()).isEqualTo(1);
    assertThat(summary.cells().get(xlfCell).count()).isEqualTo(1);
    assertThat(summary.bySymbol()).containsOnlyKeys("SPY", "XLF");
    assertThat(summary.bySymbol().get("SPY").count()).isEqualTo(3);
    assertThat(summary.bySymbol().get("XLF").count()).isEqualTo(1);
    assertThat(summary.overall().count()).isEqualTo(4);
    assertThat(summary.overall().meanBias()).isCloseTo(0.08 / 4, within(TOLERANCE));
    assertThat(summary.overall().meanAbsoluteError()).isCloseTo(0.10 / 4, within(TOLERANCE));
  }

  @Test
  void sums_exclusions_across_snapshots() {
    ComparisonSummary summary =
        ComparisonSummary.of(
            List.of(
                withExclusions(Map.of(ExclusionReason.ZERO_PRICE, 1)),
                withExclusions(
                    Map.of(ExclusionReason.ZERO_PRICE, 2, ExclusionReason.WIDE_SPREAD, 1))));

    Map<ExclusionReason, Integer> expected = new EnumMap<>(ExclusionReason.class);
    for (ExclusionReason reason : ExclusionReason.values()) {
      expected.put(reason, 0);
    }
    expected.put(ExclusionReason.ZERO_PRICE, 3);
    expected.put(ExclusionReason.WIDE_SPREAD, 1);
    assertThat(summary.exclusions()).containsExactlyInAnyOrderEntriesOf(expected);
  }

  @Test
  void counts_snapshots_by_status() {
    SnapshotComparison missing =
        snapshot(
            "SPY", DATE.plusDays(1), SnapshotStatus.NO_CANDLE_AT_DATE, true, List.of(), Map.of());

    ComparisonSummary summary =
        ComparisonSummary.of(
            List.of(
                compared("SPY", atTheMoney(100, 0.01)),
                missing,
                compared("XLF", atTheMoney(100, 0.01))));

    assertThat(summary.snapshots())
        .containsExactlyInAnyOrderEntriesOf(
            Map.of(
                SnapshotStatus.COMPARED, 2,
                SnapshotStatus.NO_CANDLE_AT_DATE, 1,
                SnapshotStatus.INSUFFICIENT_HISTORY, 0));
    assertThat(summary.overall().count()).isEqualTo(2);
  }

  @Test
  void counts_snapshots_with_market_dividend() {
    SnapshotComparison profileDividend =
        snapshot(
            "SPY",
            DATE.plusDays(1),
            SnapshotStatus.COMPARED,
            false,
            List.of(atTheMoney(100, 0.01)),
            Map.of());

    ComparisonSummary summary =
        ComparisonSummary.of(
            List.of(
                compared("SPY", atTheMoney(100, 0.01)),
                profileDividend,
                compared("XLF", atTheMoney(100, 0.01))));

    assertThat(summary.snapshotsWithMarketDividend()).isEqualTo(2);
  }

  @Test
  void order_of_input_does_not_matter() {
    List<SnapshotComparison> snapshots = new ArrayList<>();
    String[] symbols = {"SPY", "XLF", "QQQ"};
    TenorBucket[] tenors = TenorBucket.values();
    Random values = new Random(5);
    for (int day = 0; day < 9; day++) {
      List<ContractComparison> contracts = new ArrayList<>();
      for (int i = 0; i < 12; i++) {
        contracts.add(
            comparison(
                i % 2 == 0 ? OptionType.CALL : OptionType.PUT,
                90 + i,
                tenors[i % tenors.length],
                MoneynessBucket.values()[i % 3],
                (values.nextDouble() - 0.5) * 0.1,
                0.1 + values.nextDouble()));
      }
      snapshots.add(
          snapshot(
              symbols[day % symbols.length],
              DATE.plusDays(day),
              SnapshotStatus.COMPARED,
              day % 2 == 0,
              contracts,
              Map.of(ExclusionReason.values()[day % 6], day)));
    }
    ComparisonSummary reference = ComparisonSummary.of(snapshots);

    List<SnapshotComparison> shuffled = new ArrayList<>(snapshots);
    Collections.shuffle(shuffled, new Random(11));
    assertThat(shuffled).isNotEqualTo(snapshots);

    assertThat(ComparisonSummary.of(shuffled)).isEqualTo(reference);
    assertThat(reference.overall().count()).isEqualTo(108);
  }

  @Test
  void empty_input_gives_an_empty_summary() {
    ComparisonSummary summary = ComparisonSummary.of(List.of());

    assertThat(summary.overall()).isEqualTo(ErrorStats.EMPTY);
    assertThat(summary.bySymbol()).isEmpty();
    assertThat(summary.cells()).isEmpty();
    assertThat(summary.exclusions().values()).allMatch(count -> count == 0);
    assertThat(summary.snapshots().values()).allMatch(count -> count == 0);
    assertThat(summary.snapshotsWithMarketDividend()).isZero();
  }
}
