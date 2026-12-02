/**
 * Casos de uso y orquestación: valida reglas de negocio, coordina el dominio y la persistencia y
 * expone resultados a la capa {@code api}.
 *
 * <p>No conoce HTTP. Puede depender de {@code domain} y {@code persistence}. Las excepciones van en
 * {@code exceptions} y las propiedades en {@code properties}.
 */
package com.simulator.service;
