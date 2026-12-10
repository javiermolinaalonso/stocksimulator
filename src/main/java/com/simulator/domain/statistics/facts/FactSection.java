package com.simulator.domain.statistics.facts;

// Sellada para que el mapper de la API recorra las secciones con un switch exhaustivo y no pueda
// olvidar una nueva.
public sealed interface FactSection
    permits ReturnDistribution, ReturnMemory, LeverageEffect, GapsAndVolume {}
