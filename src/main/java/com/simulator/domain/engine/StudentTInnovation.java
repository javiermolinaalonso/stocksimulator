package com.simulator.domain.engine;

public record StudentTInnovation(double degreesOfFreedom) {

  public StudentTInnovation {
    if (!Double.isFinite(degreesOfFreedom) || degreesOfFreedom <= 2) {
      throw new IllegalArgumentException(
          "Degrees of freedom must be finite and greater than 2: " + degreesOfFreedom);
    }
  }

  // Método polar de Bailey (1994): solo consume nextDouble() y su tasa de aceptación (pi/4) no
  // depende de nu, así que con la misma semilla todos los nu comparten los mismos uniformes.
  public double next(RandomProvider random) {
    double u;
    double w;
    do {
      u = 2 * random.nextDouble() - 1;
      double v = 2 * random.nextDouble() - 1;
      w = u * u + v * v;
    } while (w >= 1 || w == 0);
    double t = u * Math.sqrt(degreesOfFreedom * (Math.pow(w, -2 / degreesOfFreedom) - 1) / w);
    // La t tiene varianza nu/(nu-2); se reescala a varianza 1 para que sea intercambiable con z.
    return t * Math.sqrt((degreesOfFreedom - 2) / degreesOfFreedom);
  }
}
