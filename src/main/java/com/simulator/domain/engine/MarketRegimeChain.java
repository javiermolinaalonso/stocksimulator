package com.simulator.domain.engine;

import java.util.List;
import java.util.Objects;

/**
 * Cadena de Markov de regímenes ocultos, definida por la duración media de cada régimen y por a
 * dónde se va al salir de él. Es la única fuente de la matriz de transición, la distribución
 * estacionaria y el reparto de deriva y volatilidad que conserva los del perfil.
 */
public final class MarketRegimeChain {

  private static final MarketRegime[] REGIMES = MarketRegime.values();
  private static final int SIZE = REGIMES.length;
  private static final double ROW_SUM_TOLERANCE = 1e-9;

  private final int[] meanDurations = new int[SIZE];
  private final double[][] transition = new double[SIZE][SIZE];
  private final double[] stationary = new double[SIZE];
  private final double[] volatilityMultipliers = new double[SIZE];
  private final double[] driftShifts = new double[SIZE];
  private final double[] initialCdf;
  private final double[][] transitionCdf = new double[SIZE][];

  public MarketRegimeChain(List<RegimeSpec> regimes, List<List<Double>> exitShares) {
    double[][] exits = validatedExits(regimes, exitShares);

    for (int i = 0; i < SIZE; i++) {
      meanDurations[i] = regimes.get(i).meanDurationSessions();
      for (int j = 0; j < SIZE; j++) {
        transition[i][j] =
            i == j ? (meanDurations[i] - 1.0) / meanDurations[i] : exits[i][j] / meanDurations[i];
      }
    }

    fillStationary(exits);
    fillMultipliers(regimes);

    initialCdf = cumulative(stationary);
    for (int i = 0; i < SIZE; i++) {
      transitionCdf[i] = cumulative(transition[i]);
    }
  }

  public int meanDuration(MarketRegime regime) {
    return meanDurations[regime.ordinal()];
  }

  public double transitionProbability(MarketRegime from, MarketRegime to) {
    return transition[from.ordinal()][to.ordinal()];
  }

  public double stationaryProbability(MarketRegime regime) {
    return stationary[regime.ordinal()];
  }

  public double volatilityMultiplier(MarketRegime regime) {
    return volatilityMultipliers[regime.ordinal()];
  }

  public double driftShift(MarketRegime regime) {
    return driftShifts[regime.ordinal()];
  }

  public double regimeDrift(MarketRegime regime, double annualDrift, double annualVolatility) {
    return annualDrift + annualVolatility * driftShift(regime);
  }

  public double regimeVolatility(MarketRegime regime, double annualVolatility) {
    return annualVolatility * volatilityMultiplier(regime);
  }

  public MarketRegime initial(RandomProvider random) {
    return draw(initialCdf, random);
  }

  public MarketRegime next(MarketRegime current, RandomProvider random) {
    return draw(transitionCdf[current.ordinal()], random);
  }

  // Con ν la estacionaria de las salidas J, πP = π equivale a que π_i / D_i sea estacionaria de J,
  // es decir, π_i ∝ ν_i·D_i. ν_i es la suma de pesos de los árboles que desembocan en i (teorema
  // del árbol de Markov), válida solo para tres estados: por eso el tamaño está fijado.
  private void fillStationary(double[][] exits) {
    double[] weights = new double[SIZE];
    double total = 0;
    for (int i = 0; i < SIZE; i++) {
      int j = (i + 1) % SIZE;
      int k = (i + 2) % SIZE;
      double tree =
          exits[j][i] * exits[k][i] + exits[j][k] * exits[k][i] + exits[k][j] * exits[j][i];
      weights[i] = tree * meanDurations[i];
      total += weights[i];
    }
    for (int i = 0; i < SIZE; i++) {
      stationary[i] = weights[i] / total;
    }
  }

  // Dividir por la varianza media estacionaria (no por la volatilidad media) deja Σπ·σ_i² = σ², y
  // centrar la inclinación deja Σπ·μ_i = μ: con ambas, el log-rendimiento medio es el del perfil.
  private void fillMultipliers(List<RegimeSpec> regimes) {
    double meanSquaredLevel = 0;
    double meanTilt = 0;
    for (int i = 0; i < SIZE; i++) {
      RegimeSpec spec = regimes.get(i);
      meanSquaredLevel += stationary[i] * spec.volatilityLevel() * spec.volatilityLevel();
      meanTilt += stationary[i] * spec.driftTilt();
    }
    double levelScale = Math.sqrt(meanSquaredLevel);
    for (int i = 0; i < SIZE; i++) {
      volatilityMultipliers[i] = regimes.get(i).volatilityLevel() / levelScale;
      driftShifts[i] = regimes.get(i).driftTilt() - meanTilt;
    }
  }

  // El último régimen con probabilidad positiva absorbe el residuo de redondeo de la suma, así u
  // nunca cae en un régimen de probabilidad cero ni fuera de la tabla.
  private static double[] cumulative(double[] probabilities) {
    double[] cdf = new double[SIZE];
    double running = 0;
    int lastPositive = 0;
    for (int i = 0; i < SIZE; i++) {
      running += probabilities[i];
      cdf[i] = running;
      if (probabilities[i] > 0) {
        lastPositive = i;
      }
    }
    cdf[lastPositive] = Double.POSITIVE_INFINITY;
    return cdf;
  }

  private static MarketRegime draw(double[] cdf, RandomProvider random) {
    double u = random.nextDouble();
    int i = 0;
    while (u >= cdf[i]) {
      i++;
    }
    return REGIMES[i];
  }

  private static double[][] validatedExits(
      List<RegimeSpec> regimes, List<List<Double>> exitShares) {
    Objects.requireNonNull(regimes, "regimes");
    Objects.requireNonNull(exitShares, "exitShares");
    requireSize(regimes.size(), "regimes");
    requireSize(exitShares.size(), "exitShares rows");

    double[][] exits = new double[SIZE][SIZE];
    for (int i = 0; i < SIZE; i++) {
      List<Double> row = exitShares.get(i);
      requireSize(row.size(), "exitShares columns");
      double sum = 0;
      for (int j = 0; j < SIZE; j++) {
        double share = row.get(j);
        if (!Double.isFinite(share) || share < 0) {
          throw new IllegalArgumentException("exitShares must be finite and not negative");
        }
        if (i == j && share != 0) {
          throw new IllegalArgumentException("exitShares diagonal must be zero");
        }
        exits[i][j] = share;
        sum += share;
      }
      if (Math.abs(sum - 1) > ROW_SUM_TOLERANCE) {
        throw new IllegalArgumentException("each exitShares row must sum to 1");
      }
    }
    return exits;
  }

  private static void requireSize(int actual, String name) {
    if (actual != SIZE) {
      throw new IllegalArgumentException(name + " must have exactly " + SIZE + " entries");
    }
  }
}
