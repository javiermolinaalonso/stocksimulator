package com.simulator.domain.estimation;

import java.util.Arrays;
import java.util.Comparator;
import java.util.function.ToDoubleFunction;

public final class NelderMead {

  private static final double REFLECTION = 1;
  private static final double EXPANSION = 2;
  private static final double CONTRACTION = 0.5;
  private static final double SHRINKAGE = 0.5;

  private final int maxEvaluations;
  private final double valueTolerance;
  private final double pointTolerance;

  public NelderMead(int maxEvaluations, double valueTolerance, double pointTolerance) {
    if (maxEvaluations < 1) {
      throw new IllegalArgumentException("maxEvaluations must be positive");
    }
    if (!(valueTolerance > 0) || !(pointTolerance > 0)) {
      throw new IllegalArgumentException("tolerances must be positive");
    }
    this.maxEvaluations = maxEvaluations;
    this.valueTolerance = valueTolerance;
    this.pointTolerance = pointTolerance;
  }

  public Minimum minimize(ToDoubleFunction<double[]> objective, double[] start, double[] steps) {
    requireValid(start, steps);
    Search search = new Search(objective);
    Vertex best = search.evaluate(start.clone());
    if (!Double.isFinite(best.value())) {
      throw new IllegalArgumentException("objective must be finite at the start");
    }
    while (search.evaluations < maxEvaluations) {
      Vertex[] simplex = search.simplexAround(best, steps);
      while (!isCollapsed(simplex) && search.evaluations < maxEvaluations) {
        search.iterate(simplex);
      }
      // Un símplex puede colapsar lejos del mínimo: solo vale si reiniciar ya no mejora.
      boolean converged =
          isCollapsed(simplex) && best.value() - simplex[0].value() < valueTolerance;
      best = simplex[0];
      if (converged) {
        return search.result(best, true);
      }
    }
    return search.result(best, false);
  }

  // El tamaño cuenta además del valor: dos vértices simétricos respecto al mínimo valen lo mismo.
  private boolean isCollapsed(Vertex[] simplex) {
    Vertex best = simplex[0];
    if (simplex[simplex.length - 1].value() - best.value() > valueTolerance) {
      return false;
    }
    for (Vertex vertex : simplex) {
      for (int i = 0; i < best.point().length; i++) {
        if (Math.abs(vertex.point()[i] - best.point()[i]) > pointTolerance) {
          return false;
        }
      }
    }
    return true;
  }

  private static void requireValid(double[] start, double[] steps) {
    if (start.length == 0 || steps.length != start.length) {
      throw new IllegalArgumentException("start and steps must have the same non-zero length");
    }
    for (double step : steps) {
      if (step == 0) {
        throw new IllegalArgumentException("steps must not be zero");
      }
    }
  }

  private record Vertex(double[] point, double value) {}

  private static final class Search {

    private final ToDoubleFunction<double[]> objective;
    private int evaluations;

    Search(ToDoubleFunction<double[]> objective) {
      this.objective = objective;
    }

    Vertex evaluate(double[] point) {
      evaluations++;
      double value = objective.applyAsDouble(point);
      return new Vertex(point, Double.isFinite(value) ? value : Double.POSITIVE_INFINITY);
    }

    Vertex[] simplexAround(Vertex origin, double[] steps) {
      Vertex[] simplex = new Vertex[steps.length + 1];
      simplex[0] = origin;
      for (int i = 0; i < steps.length; i++) {
        double[] point = origin.point().clone();
        point[i] += steps[i];
        simplex[i + 1] = evaluate(point);
      }
      sort(simplex);
      return simplex;
    }

    void iterate(Vertex[] simplex) {
      int last = simplex.length - 1;
      Vertex worst = simplex[last];
      double[] centroid = centroidWithoutWorst(simplex);
      Vertex reflected = evaluate(along(centroid, worst.point(), REFLECTION));
      if (reflected.value() < simplex[0].value()) {
        Vertex expanded = evaluate(along(centroid, worst.point(), EXPANSION));
        simplex[last] = expanded.value() < reflected.value() ? expanded : reflected;
      } else if (reflected.value() < simplex[last - 1].value()) {
        simplex[last] = reflected;
      } else {
        double factor = reflected.value() < worst.value() ? CONTRACTION : -CONTRACTION;
        Vertex contracted = evaluate(along(centroid, worst.point(), factor));
        // Con «<=» un objetivo plano contraería siempre el mismo vértice y no convergería.
        if (contracted.value() < Math.min(reflected.value(), worst.value())) {
          simplex[last] = contracted;
        } else {
          shrink(simplex);
        }
      }
      sort(simplex);
    }

    Minimum result(Vertex best, boolean converged) {
      return new Minimum(best.point(), best.value(), evaluations, converged);
    }

    private void shrink(Vertex[] simplex) {
      for (int i = 1; i < simplex.length; i++) {
        simplex[i] = evaluate(along(simplex[0].point(), simplex[i].point(), -SHRINKAGE));
      }
    }

    private static double[] centroidWithoutWorst(Vertex[] simplex) {
      int dimension = simplex.length - 1;
      double[] centroid = new double[dimension];
      for (int k = 0; k < dimension; k++) {
        for (int i = 0; i < dimension; i++) {
          centroid[i] += simplex[k].point()[i] / dimension;
        }
      }
      return centroid;
    }

    private static double[] along(double[] origin, double[] away, double factor) {
      double[] point = new double[origin.length];
      for (int i = 0; i < origin.length; i++) {
        point[i] = origin[i] + factor * (origin[i] - away[i]);
      }
      return point;
    }

    // Arrays.sort es estable con objetos: los empates no dependen de la implementación.
    private static void sort(Vertex[] simplex) {
      Arrays.sort(simplex, Comparator.comparingDouble(Vertex::value));
    }
  }
}
