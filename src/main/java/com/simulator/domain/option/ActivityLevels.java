package com.simulator.domain.option;

record ActivityLevels(double atmVolume, double atmOpenInterest, double distanceDecay) {

  long volume(double distance) {
    return decayed(atmVolume, distance);
  }

  long openInterest(double distance) {
    return decayed(atmOpenInterest, distance);
  }

  // Math.round es no decreciente y |d| hace el perfil simétrico: el redondeo conserva la monotonía.
  private long decayed(double atTheMoney, double distance) {
    if (!Double.isFinite(distance)) {
      throw new IllegalArgumentException("La distancia al ATM debe ser finita: " + distance);
    }
    return Math.round(atTheMoney * Math.exp(-distanceDecay * Math.abs(distance)));
  }
}
