import { escapeHtml } from "../dom";

export interface ValuePairText {
  strategy: string;
  dca: string;
}

export function pairMarkup(pair: ValuePairText): string {
  return `<span class="value-pair"><span>${escapeHtml(pair.strategy)}</span><span>/</span><span>${escapeHtml(pair.dca)}</span></span>`;
}
