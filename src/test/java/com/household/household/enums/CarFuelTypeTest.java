package com.household.household.enums;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class CarFuelTypeTest {

    @Test
    void fromString_parsesPlugInHybridVariants() {
        assertEquals(CarFuelType.PLUG_IN_HYBRID, CarFuelType.fromString("PLUG-IN HYBRID"));
        assertEquals(CarFuelType.PLUG_IN_HYBRID, CarFuelType.fromString("Plug-In Hybrid"));
        assertEquals(CarFuelType.PLUG_IN_HYBRID, CarFuelType.fromString("Plug In Hybrid"));
        assertEquals(CarFuelType.PLUG_IN_HYBRID, CarFuelType.fromString("PLUG_IN_HYBRID"));
        assertEquals(CarFuelType.DIESEL_STRONG_HYBRID, CarFuelType.fromString("DIESEL STRONG HYBRID"));
        assertEquals(CarFuelType.PETROL_ELECTRIC_PLUG_IN_HYBRID,
                CarFuelType.fromString("PETROL / ELECTRIC (PLUG-IN HYBRID)"));
    }
}
