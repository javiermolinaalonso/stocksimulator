/**
 * Modelo y motor de simulación en Java puro.
 *
 * <p>Reglas duras: sin Spring, Hibernate, JPA, Jackson ni acceso al reloj o aleatoriedad globales.
 * Toda la aleatoriedad se inyecta mediante una semilla explícita. ArchUnit y {@code
 * DomainPurityTest} verifican estas reglas en cada build. Se organiza en {@code model}, {@code
 * engine} y {@code port}.
 */
package com.simulator.domain;
