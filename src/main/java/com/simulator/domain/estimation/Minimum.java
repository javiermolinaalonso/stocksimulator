package com.simulator.domain.estimation;

public record Minimum(double[] point, double value, int evaluations, boolean converged) {

  public Minimum {
    point = point.clone();
  }

  @Override
  public double[] point() {
    return point.clone();
  }
}
