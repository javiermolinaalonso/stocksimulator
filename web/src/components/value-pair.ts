import { escapeHtml } from "../dom";
import type { Side, ValuePair } from "../strategy-simulation/summary";

function sideClass(pair: ValuePair, side: Side): string {
  if (pair.better === null) {
    return "";
  }
  return ` class="${pair.better === side ? "value-pair-better" : "value-pair-worse"}"`;
}

export function pairMarkup(pair: ValuePair): string {
  return `<span class="value-pair"><span${sideClass(pair, "strategy")}>${escapeHtml(pair.strategy)}</span><span>/</span><span${sideClass(pair, "dca")}>${escapeHtml(pair.dca)}</span></span>`;
}
