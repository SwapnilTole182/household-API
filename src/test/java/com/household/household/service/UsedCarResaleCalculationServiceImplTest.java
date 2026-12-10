package com.household.household.service;

import com.household.household.dto.request.UsedCarResaleCalculationRequest;
import com.household.household.dto.response.UsedCarProductResponse;
import com.household.household.dto.response.UsedCarResaleCalculationResponse;
import com.household.household.enums.ApplianceCondition;
import com.household.household.enums.TransactionType;
import com.household.household.enums.VehicleOwnership;
import com.household.household.service.serviceImpl.UsedCarResaleCalculationServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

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
        when(productSearchService.searchProduct("MARUTI_SUZUKI", "Swift", "VXI", "PETROL"))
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
        when(productSearchService.searchProduct("MARUTI_SUZUKI", "Swift", "VXI", "PETROL"))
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
        when(productSearchService.searchProduct("MARUTI_SUZUKI", "Swift", "VXI", "PETROL"))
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
}
