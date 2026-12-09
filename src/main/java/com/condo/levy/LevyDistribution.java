package com.condo.levy;

/**
 * FIXED_PER_APARTMENT: el mismo monto a cada apartamento. EQUAL_SPLIT: un total repartido en partes iguales.
 * PROPORTIONAL_TO_FEE: un total repartido en proporción a la cuota mensual de cada apartamento.
 */
public enum LevyDistribution { FIXED_PER_APARTMENT, EQUAL_SPLIT, PROPORTIONAL_TO_FEE }
