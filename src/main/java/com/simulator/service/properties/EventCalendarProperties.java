package com.simulator.service.properties;

import com.simulator.domain.event.EarningsCalendarParameters;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "simulator.events")
public record EventCalendarProperties(
    Integer earningsIntervalSessions, Double defaultExpectedMove) {

  // Los valores por defecto viven solo en el dominio; aquí se heredan en vez de duplicarlos.
  // Construir los parámetros hace que una configuración inválida falle al arrancar.
  public EventCalendarProperties {
    EarningsCalendarParameters standard = EarningsCalendarParameters.standard();
    if (earningsIntervalSessions == null) {
      earningsIntervalSessions = standard.intervalSessions();
    }
    if (defaultExpectedMove == null) {
      defaultExpectedMove = standard.expectedMove();
    }
    new EarningsCalendarParameters(
        earningsIntervalSessions, defaultExpectedMove, standard.indexProfileIds());
  }

  public EarningsCalendarParameters parameters() {
    return new EarningsCalendarParameters(
        earningsIntervalSessions,
        defaultExpectedMove,
        EarningsCalendarParameters.standard().indexProfileIds());
  }
}
