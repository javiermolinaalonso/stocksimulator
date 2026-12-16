package com.simulator.domain.rates;

import java.util.Comparator;
import java.util.List;

public record RateCurve(List<Node> nodes) {

  public record Node(double tenorYears, double rate) {}

  private static final double FLAT_TENOR_YEARS = 1.0;

  public RateCurve {
    List<Node> sorted =
        nodes.stream().sorted(Comparator.comparingDouble(Node::tenorYears)).toList();
    if (sorted.isEmpty()) {
      throw new IllegalArgumentException("A rate curve needs at least one node");
    }
    for (int i = 0; i < sorted.size(); i++) {
      Node node = sorted.get(i);
      if (!Double.isFinite(node.tenorYears()) || node.tenorYears() <= 0.0) {
        throw new IllegalArgumentException(
            "Node tenor must be finite and positive, got " + node.tenorYears());
      }
      if (!Double.isFinite(node.rate())) {
        throw new IllegalArgumentException("Node rate must be finite, got " + node.rate());
      }
      if (i > 0 && sorted.get(i - 1).tenorYears() == node.tenorYears()) {
        throw new IllegalArgumentException("Duplicate node tenor " + node.tenorYears());
      }
    }
    nodes = List.copyOf(sorted);
  }

  public static RateCurve of(List<Node> nodes) {
    return new RateCurve(nodes);
  }

  public static RateCurve flat(double rate) {
    return new RateCurve(List.of(new Node(FLAT_TENOR_YEARS, rate)));
  }

  public double rate(double years) {
    if (!Double.isFinite(years) || years < 0.0) {
      throw new IllegalArgumentException("Years must be finite and non-negative, got " + years);
    }
    // Fuera de los plazos observados el tipo es plano: no se extrapola.
    Node first = nodes.getFirst();
    if (years <= first.tenorYears()) {
      return first.rate();
    }
    Node last = nodes.getLast();
    if (years >= last.tenorYears()) {
      return last.rate();
    }
    int upper = 1;
    while (nodes.get(upper).tenorYears() < years) {
      upper++;
    }
    Node lo = nodes.get(upper - 1);
    Node hi = nodes.get(upper);
    double weight = (years - lo.tenorYears()) / (hi.tenorYears() - lo.tenorYears());
    // Forma convexa en lugar de lo + (hi - lo)·w: devuelve el tipo del nodo exactamente en el nodo.
    return (1.0 - weight) * lo.rate() + weight * hi.rate();
  }
}
