import { valueDomain, type PriceDomain } from "../chart/scale";
import { formatPrice } from "../format";

export interface EquityCurve {
  strategy: readonly number[];
  dca: readonly number[];
  contributed: readonly number[];
}

export interface EquityRow {
  label: string;
  value: string;
}

export function sliceEquity(equity: EquityCurve, start: number): EquityCurve {
  return {
    strategy: equity.strategy.slice(start),
    dca: equity.dca.slice(start),
    contributed: equity.contributed.slice(start),
  };
}

export function equityDomain(equity: EquityCurve): PriceDomain {
  return valueDomain([...equity.strategy, ...equity.dca, ...equity.contributed]);
}

export function equityAt(equity: EquityCurve, index: number): EquityRow[] | null {
  const strategy = equity.strategy[index];
  const dca = equity.dca[index];
  const contributed = equity.contributed[index];
  if (strategy === undefined || dca === undefined || contributed === undefined) {
    return null;
  }
  return [
    { label: "Estrategia", value: formatPrice(strategy) },
    { label: "DCA", value: formatPrice(dca) },
    { label: "Aportado", value: formatPrice(contributed) },
  ];
}

export function hasEquity(equity: EquityCurve | undefined): equity is EquityCurve {
  return equity !== undefined && equity.strategy.length > 0;
}
