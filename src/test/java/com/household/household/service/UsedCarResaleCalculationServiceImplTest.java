package com.household.household.service;

import com.household.household.dto.request.UsedCarResaleCalculationRequest;
import com.household.household.dto.response.UsedCarProductResponse;
import com.household.household.dto.response.UsedCarResaleCalculationResponse;
import com.household.household.enums.ApplianceCondition;
import com.household.household.enums.TransactionType;
import com.household.household.enums.VehicleOwnership;
import com.household.household.service.serviceImpl.UsedCarResaleCalculationServiceImpl;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UsedCarResaleCalculationServiceImplTest {

    @Mock
    private UsedCarProductSearchService productSearchService;

    private UsedCarResaleCalculationServiceImpl calculationService;

    @BeforeEach
    void setUp() {
        Clock fixedClock = Clock.fixed(Instant.parse("2026-06-01T00:00:00Z"), ZoneOffset.UTC);
        calculationService = new UsedCarResaleCalculationServiceImpl(productSearchService, fixedClock);
    }

    @Test
    void calculate_clampsHighMileageDeductionSoResaleNeverGoesNegative() {
        when(productSearchService.searchProduct("MARUTI_SUZUKI", "Swift", "VXI", "PETROL", null))
                .thenReturn(UsedCarProductResponse.builder()
                        .company("MARUTI_SUZUKI")
                        .modelName("Swift")
                        .variant("VXI")
                        .launchYear(2022)
                        .fuelType("PETROL")
                        .onRoadLaunchingPrice(new BigDecimal("800000"))
                        .build());

        UsedCarResaleCalculationRequest request = UsedCarResaleCalculationRequest.builder()
                .company("MARUTI_SUZUKI")
                .modelName("Swift")
                .variant("VXI")
                .fuelType("PETROL")
                .condition(ApplianceCondition.GOOD)
                .totalKmDriven(3_000_000)
                .ownership(VehicleOwnership.FIRST)
                .build();

        UsedCarResaleCalculationResponse response =
                calculationService.calculate(request, TransactionType.CUSTOMER_TO_CUSTOMER);

        assertEquals(0, BigDecimal.ZERO.compareTo(response.getCalculation().getMinFinalResaleValue()));
        assertEquals(0, BigDecimal.ZERO.compareTo(response.getCalculation().getMaxFinalResaleValue()));
        assertEquals("100.00%", response.getCalculation().getTotalKmDeductionPercent());
    }

    @Test
    void calculate_throwsIllegalArgumentExceptionWhenLaunchingPriceIsZero() {
        when(productSearchService.searchProduct("MARUTI_SUZUKI", "Swift", "VXI", "PETROL", null))
                .thenReturn(UsedCarProductResponse.builder()
                        .company("MARUTI_SUZUKI")
                        .modelName("Swift")
                        .variant("VXI")
                        .launchYear(2022)
                        .fuelType("PETROL")
                        .onRoadLaunchingPrice(BigDecimal.ZERO)
                        .build());

        UsedCarResaleCalculationRequest request = UsedCarResaleCalculationRequest.builder()
                .company("MARUTI_SUZUKI")
                .modelName("Swift")
                .variant("VXI")
                .fuelType("PETROL")
                .condition(ApplianceCondition.GOOD)
                .totalKmDriven(10_000)
                .ownership(VehicleOwnership.FIRST)
                .build();

        assertThrows(IllegalArgumentException.class,
                () -> calculationService.calculate(request, TransactionType.CUSTOMER_TO_CUSTOMER));
    }

    @Test
    void calculate_usesExShowroomPriceWhenOnRoadLaunchingPriceIsNull() {
        when(productSearchService.searchProduct("MARUTI_SUZUKI", "Swift", "VXI", "PETROL", null))
                .thenReturn(UsedCarProductResponse.builder()
                        .company("MARUTI_SUZUKI")
                        .modelName("Swift")
                        .variant("VXI")
                        .launchYear(2025)
                        .fuelType("PETROL")
                        .exShowroomPrice(new BigDecimal("700000"))
                        .build());

        UsedCarResaleCalculationRequest request = UsedCarResaleCalculationRequest.builder()
                .company("MARUTI_SUZUKI")
                .modelName("Swift")
                .variant("VXI")
                .fuelType("PETROL")
                .condition(ApplianceCondition.GOOD)
                .totalKmDriven(5_000)
                .ownership(VehicleOwnership.FIRST)
                .build();

        UsedCarResaleCalculationResponse response =
                calculationService.calculate(request, TransactionType.CUSTOMER_TO_CUSTOMER);

        // 2025 -> 2026 (1 year): 700000 * 0.40 = 280000.00; 5000 km -> 5 * 0.05% = 0.25% -> 279300.00
        assertEquals(0, new BigDecimal("279300.00").compareTo(response.getCalculation().getMinFinalResaleValue()));
        assertEquals(0, new BigDecimal("279300.00").compareTo(response.getCalculation().getMaxFinalResaleValue()));
    }

    @Test
    void calculate_passesOptionalLaunchYearToSearchServiceAndValidatesBounds() {
        when(productSearchService.searchProduct("MARUTI_SUZUKI", "Swift", "VXI", "PETROL", 2021))
                .thenReturn(UsedCarProductResponse.builder()
                        .company("MARUTI_SUZUKI")
                        .modelName("Swift")
                        .variant("VXI")
                        .launchYear(2021)
                        .fuelType("PETROL")
                        .onRoadLaunchingPrice(new BigDecimal("680000"))
                        .build());

        UsedCarResaleCalculationRequest validWithYear = UsedCarResaleCalculationRequest.builder()
                .company("MARUTI_SUZUKI")
                .modelName("Swift")
                .variant("VXI")
                .fuelType("PETROL")
                .launchYear(2021)
                .condition(ApplianceCondition.GOOD)
                .totalKmDriven(0)
                .ownership(VehicleOwnership.FIRST)
                .build();

        UsedCarResaleCalculationResponse response =
                calculationService.calculate(validWithYear, TransactionType.CUSTOMER_TO_CUSTOMER);

        assertEquals(2021, response.getCalculation().getLaunchYear());
        assertEquals(5, response.getCalculation().getYearsOfUse());

        Validator validator = Validation.buildDefaultValidatorFactory().getValidator();
        Set<ConstraintViolation<UsedCarResaleCalculationRequest>> validViolations = validator.validate(validWithYear);
        assertTrue(validViolations.isEmpty());

        UsedCarResaleCalculationRequest validWithoutYear = UsedCarResaleCalculationRequest.builder()
                .company("MARUTI_SUZUKI")
                .modelName("Swift")
                .variant("VXI")
                .fuelType("PETROL")
                .condition(ApplianceCondition.GOOD)
                .totalKmDriven(0)
                .ownership(VehicleOwnership.FIRST)
                .build();
        assertTrue(validator.validate(validWithoutYear).isEmpty());

        UsedCarResaleCalculationRequest invalidYear = UsedCarResaleCalculationRequest.builder()
                .company("MARUTI_SUZUKI")
                .modelName("Swift")
                .variant("VXI")
                .fuelType("PETROL")
                .launchYear(1800)
                .condition(ApplianceCondition.GOOD)
                .totalKmDriven(0)
                .ownership(VehicleOwnership.FIRST)
                .build();
        assertFalse(validator.validate(invalidYear).isEmpty());
    }
}
