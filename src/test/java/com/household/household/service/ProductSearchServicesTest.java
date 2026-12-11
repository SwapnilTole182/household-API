package com.household.household.service;

import com.household.household.dto.response.UsedCarProductResponse;
import com.household.household.entity.AcData;
import com.household.household.entity.UsedCarData;
import com.household.household.entity.WashingMachineData;
import com.household.household.enums.*;
import com.household.household.exception.UsedCarProductNotFoundException;
import com.household.household.repository.AcDataRepository;
import com.household.household.repository.UsedCarDataRepository;
import com.household.household.repository.WashingMachineDataRepository;
import com.household.household.service.serviceImpl.AcProductSearchServiceImpl;
import com.household.household.service.serviceImpl.UsedCarProductSearchServiceImpl;
import com.household.household.service.serviceImpl.WashingMachineProductSearchServiceImpl;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ProductSearchServicesTest {

    @Mock
    private AcDataRepository acDataRepository;

    @Mock
    private WashingMachineDataRepository washingMachineDataRepository;

    @Mock
    private UsedCarDataRepository usedCarDataRepository;

    @Test
    void searchServices_trimWhitespaceBeforeQueryingRepositories() {
        AcProductSearchServiceImpl acSearch = new AcProductSearchServiceImpl(acDataRepository);
        when(acDataRepository.findExactMatch(
                AcBrand.LG, "Dual Cool", AcType.SPLIT, new BigDecimal("1.5"), AcInverterType.INVERTER, 5))
                .thenReturn(Optional.of(AcData.builder()
                        .year(2024).brand(AcBrand.LG).modelName("Dual Cool")
                        .acType(AcType.SPLIT).capacityInTon(new BigDecimal("1.5"))
                        .inverterNonInverter(AcInverterType.INVERTER).starRating(5)
                        .launchingPrice(new BigDecimal("45000")).build()));

        assertEquals("Dual Cool",
                acSearch.searchProduct("LG", "  Dual Cool  ", "Split", new BigDecimal("1.5"), "Inverter", 5)
                        .getModelName());
        verify(acDataRepository).findExactMatch(
                AcBrand.LG, "Dual Cool", AcType.SPLIT, new BigDecimal("1.5"), AcInverterType.INVERTER, 5);

        WashingMachineProductSearchServiceImpl wmSearch =
                new WashingMachineProductSearchServiceImpl(washingMachineDataRepository);
        when(washingMachineDataRepository.findExactMatch(
                WashingMachineBrand.BOSCH, "WAJ2416SIN", WashingType.FULLY_AUTOMATIC,
                new BigDecimal("7.0"), WashingMachineLoadingType.FRONT_LOAD))
                .thenReturn(Optional.of(WashingMachineData.builder()
                        .year(2024).brand(WashingMachineBrand.BOSCH).modelNumber("WAJ2416SIN")
                        .washingType(WashingType.FULLY_AUTOMATIC).capacityKg(new BigDecimal("7.0"))
                        .loadingType(WashingMachineLoadingType.FRONT_LOAD)
                        .launchingPrice(new BigDecimal("32000")).build()));

        assertEquals("WAJ2416SIN",
                wmSearch.searchProduct("Bosch", " WAJ2416SIN ", "Fully Automatic", new BigDecimal("7.0"), "Front Load")
                        .getModelNumber());

        UsedCarProductSearchServiceImpl carSearch = new UsedCarProductSearchServiceImpl(usedCarDataRepository);
        when(usedCarDataRepository
                .findFirstByCompanyAndModelNameIgnoreCaseAndVariantIgnoreCaseAndFuelTypeOrderByLaunchYearDesc(
                        CarCompany.MARUTI_SUZUKI, "Swift", "VXI", CarFuelType.PETROL))
                .thenReturn(Optional.of(UsedCarData.builder()
                        .company(CarCompany.MARUTI_SUZUKI).modelName("Swift").variant("VXI")
                        .launchYear(2024).fuelType(CarFuelType.PETROL)
                        .onRoadLaunchingPrice(new BigDecimal("750000")).build()));

        assertEquals(2024,
                carSearch.searchProduct("Maruti Suzuki", " Swift ", " VXI ", "Petrol").getLaunchYear());
    }

    @Test
    void usedCarSearch_filtersByExactLaunchYearWhenProvidedAndThrows404WhenMissing() {
        UsedCarProductSearchServiceImpl carSearch = new UsedCarProductSearchServiceImpl(usedCarDataRepository);

        when(usedCarDataRepository
                .findFirstByCompanyAndModelNameIgnoreCaseAndVariantIgnoreCaseAndFuelTypeAndLaunchYear(
                        CarCompany.MARUTI_SUZUKI, "Swift", "VXI", CarFuelType.PETROL, 2021))
                .thenReturn(Optional.of(UsedCarData.builder()
                        .company(CarCompany.MARUTI_SUZUKI).modelName("Swift").variant("VXI")
                        .launchYear(2021).fuelType(CarFuelType.PETROL)
                        .onRoadLaunchingPrice(new BigDecimal("680000")).build()));

        UsedCarProductResponse found =
                carSearch.searchProduct("Maruti Suzuki", " Swift ", " VXI ", "Petrol", 2021);
        assertEquals(2021, found.getLaunchYear());
        assertEquals(new BigDecimal("680000"), found.getOnRoadLaunchingPrice());

        when(usedCarDataRepository
                .findFirstByCompanyAndModelNameIgnoreCaseAndVariantIgnoreCaseAndFuelTypeAndLaunchYear(
                        CarCompany.MARUTI_SUZUKI, "Swift", "VXI", CarFuelType.PETROL, 2019))
                .thenReturn(Optional.empty());

        assertThrows(UsedCarProductNotFoundException.class,
                () -> carSearch.searchProduct("Maruti Suzuki", "Swift", "VXI", "Petrol", 2019));
    }
}
