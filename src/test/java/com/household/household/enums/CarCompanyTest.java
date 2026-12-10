package com.household.household.enums;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class CarCompanyTest {

    @Test
    void fromString_parsesNewlyAddedCompanies() {
        assertEquals(CarCompany.BYD, CarCompany.fromString("BYD"));
        assertEquals(CarCompany.GENERAL_MOTORS, CarCompany.fromString("GENERAL MOTORS"));
        assertEquals(CarCompany.DC_DESIGN, CarCompany.fromString("DC DESIGN"));
        assertEquals(CarCompany.FORCE, CarCompany.fromString("FORCE"));
        assertEquals(CarCompany.HINDUSTAN_MOTORS, CarCompany.fromString("HINDUSTAN MOTORS"));
        assertEquals(CarCompany.JAGUAR, CarCompany.fromString("JAGUAR"));
        assertEquals(CarCompany.MERCEDES_AMG, CarCompany.fromString("MERCEDES-AMG"));
        assertEquals(CarCompany.MERCEDES_MAYBACH, CarCompany.fromString("MERCEDES-MAYBACH"));
        assertEquals(CarCompany.MITSUBISHI, CarCompany.fromString("MITSUBISHI"));
    }
}
