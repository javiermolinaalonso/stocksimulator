package com.simulator.domain.engine;

public class UnknownPriceModelException extends RuntimeException {

  public UnknownPriceModelException(String modelId) {
    super("No existe el modelo «" + modelId + "»");
  }
}
