/**
 * Adaptadores de persistencia. Implementan los puertos definidos por {@code service} o {@code
 * domain} y traducen entre el modelo y el almacenamiento (en memoria primero, base de datos
 * después).
 *
 * <p>Puede depender de {@code domain}, nunca de {@code service} ni de {@code api}.
 */
package com.simulator.persistence;
