package com.household.household.service;

import com.household.household.dto.response.ExcelImportResponse;
import com.household.household.entity.UsedCarData;
import com.household.household.repository.UsedCarDataRepository;
import com.household.household.service.serviceImpl.UsedCarDataImportServiceImpl;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.jpa.repository.Query;
import org.springframework.mock.web.MockMultipartFile;

import java.io.ByteArrayOutputStream;
import java.lang.reflect.Method;
import java.math.BigDecimal;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anySet;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class UsedCarDataImportServiceImplTest {

    @Mock
    private UsedCarDataRepository usedCarDataRepository;

    private DuplicateDetectionService duplicateDetectionService;
    private UsedCarDataImportServiceImpl importService;

    @BeforeEach
    void setUp() {
        duplicateDetectionService = new DuplicateDetectionService();
        importService = new UsedCarDataImportServiceImpl(
                usedCarDataRepository,
                new ExcelNormalizationService(),
                duplicateDetectionService
        );
    }

    @Test
    void repositoryFindRowHashMethodHasExplicitQuery() throws NoSuchMethodException {
        Method method = UsedCarDataRepository.class.getMethod("findRowHashByRowHashIn", Set.class);
        Query query = method.getAnnotation(Query.class);
        assertNotNull(query, "findRowHashByRowHashIn must declare @Query to select String hashes");
        assertTrue(query.value().contains("u.rowHash"));
    }

    @Test
    void importExcel_evaluatesFormulaCellsAndRejectsZeroOrNullPrices() throws Exception {
        byte[] bytes;
        try (XSSFWorkbook workbook = new XSSFWorkbook()) {
            Sheet sheet = workbook.createSheet("Cars");
            Row header = sheet.createRow(0);
            header.createCell(0).setCellValue("Company");
            header.createCell(1).setCellValue("Model Name");
            header.createCell(2).setCellValue("Variant");
            header.createCell(3).setCellValue("Launch Year");
            header.createCell(4).setCellValue("Fuel Type");
            header.createCell(5).setCellValue("On-Road Launching Price");
            header.createCell(6).setCellValue("Premium / Non-Premium");

            // Row 1: valid with formula price and formula year
            Row r1 = sheet.createRow(1);
            r1.createCell(0).setCellValue("Maruti Suzuki");
            r1.createCell(1).setCellValue("Swift");
            r1.createCell(2).setCellValue("VXI");
            r1.createCell(3).setCellFormula("2020+2");
            r1.createCell(4).setCellValue("Petrol");
            r1.createCell(5).setCellFormula("700000+50000");
            r1.createCell(6).setCellValue("Non-Premium");

            // Row 2: zero price -> should fail validation
            Row r2 = sheet.createRow(2);
            r2.createCell(0).setCellValue("Hyundai");
            r2.createCell(1).setCellValue("i20");
            r2.createCell(2).setCellValue("Sportz");
            r2.createCell(3).setCellValue(2023);
            r2.createCell(4).setCellValue("Petrol");
            r2.createCell(5).setCellValue(0);
            r2.createCell(6).setCellValue("Non-Premium");

            // Row 3: null price -> should fail validation
            Row r3 = sheet.createRow(3);
            r3.createCell(0).setCellValue("Tata");
            r3.createCell(1).setCellValue("Nexon");
            r3.createCell(2).setCellValue("XZ");
            r3.createCell(3).setCellValue(2023);
            r3.createCell(4).setCellValue("Diesel");
            r3.createCell(6).setCellValue("Non-Premium");

            ByteArrayOutputStream out = new ByteArrayOutputStream();
            workbook.write(out);
            bytes = out.toByteArray();
        }

        when(usedCarDataRepository.findRowHashByRowHashIn(anySet())).thenReturn(Set.of());

        MockMultipartFile file = new MockMultipartFile(
                "file", "cars.xlsx",
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                bytes
        );

        ExcelImportResponse response = importService.importExcel(file);

        assertTrue(response.isSuccess());
        assertEquals(3, response.getTotalRows());
        assertEquals(1, response.getInsertedRows());
        assertEquals(2, response.getFailedRows());
        verify(usedCarDataRepository, times(1)).saveAll(any());
    }

    @Test
    void importExcel_skipsDatabaseDuplicatesUsingRowHash() throws Exception {
        byte[] bytes;
        try (XSSFWorkbook workbook = new XSSFWorkbook()) {
            Sheet sheet = workbook.createSheet("Cars");
            Row header = sheet.createRow(0);
            header.createCell(0).setCellValue("Company");
            header.createCell(1).setCellValue("Model Name");
            header.createCell(2).setCellValue("Variant");
            header.createCell(3).setCellValue("Launch Year");
            header.createCell(4).setCellValue("Fuel Type");
            header.createCell(5).setCellValue("On-Road Launching Price");
            header.createCell(6).setCellValue("Premium / Non-Premium");

            Row r1 = sheet.createRow(1);
            r1.createCell(0).setCellValue("Maruti Suzuki");
            r1.createCell(1).setCellValue("Swift");
            r1.createCell(2).setCellValue("VXI");
            r1.createCell(3).setCellValue(2022);
            r1.createCell(4).setCellValue("Petrol");
            r1.createCell(5).setCellValue(750000);
            r1.createCell(6).setCellValue("Non-Premium");

            ByteArrayOutputStream out = new ByteArrayOutputStream();
            workbook.write(out);
            bytes = out.toByteArray();
        }

        when(usedCarDataRepository.findRowHashByRowHashIn(anySet()))
                .thenAnswer(invocation -> Set.copyOf(invocation.getArgument(0)));

        MockMultipartFile file = new MockMultipartFile(
                "file", "cars.xlsx",
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                bytes
        );

        ExcelImportResponse response = importService.importExcel(file);

        assertEquals(1, response.getDuplicateRows());
        assertEquals(0, response.getInsertedRows());
        verify(usedCarDataRepository, never()).saveAll(any());
    }

    @Test
    @SuppressWarnings("unchecked")
    void importExcel_acceptsExShowroomPriceAtColumn6() throws Exception {
        byte[] bytes;
        try (XSSFWorkbook workbook = new XSSFWorkbook()) {
            Sheet sheet = workbook.createSheet("Cars");
            Row header = sheet.createRow(0);
            header.createCell(0).setCellValue("Company");
            header.createCell(1).setCellValue("Model Name");
            header.createCell(2).setCellValue("Variant");
            header.createCell(3).setCellValue("Launch Year");
            header.createCell(4).setCellValue("Fuel Type");
            header.createCell(5).setCellValue("Ex Showroom Price");
            header.createCell(6).setCellValue("Premium / Non-Premium");

            Row r1 = sheet.createRow(1);
            r1.createCell(0).setCellValue("Maruti Suzuki");
            r1.createCell(1).setCellValue("Swift");
            r1.createCell(2).setCellValue("VXI");
            r1.createCell(3).setCellValue(2023);
            r1.createCell(4).setCellValue("Petrol");
            r1.createCell(5).setCellValue(695000);
            r1.createCell(6).setCellValue("Non-Premium");

            ByteArrayOutputStream out = new ByteArrayOutputStream();
            workbook.write(out);
            bytes = out.toByteArray();
        }

        when(usedCarDataRepository.findRowHashByRowHashIn(anySet())).thenReturn(Set.of());

        MockMultipartFile file = new MockMultipartFile(
                "file", "cars-ex-showroom.xlsx",
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                bytes
        );

        ExcelImportResponse response = importService.importExcel(file);

        assertTrue(response.isSuccess());
        assertEquals(1, response.getInsertedRows());
        assertEquals(0, response.getFailedRows());

        ArgumentCaptor<List<UsedCarData>> captor = ArgumentCaptor.forClass(List.class);
        verify(usedCarDataRepository).saveAll(captor.capture());
        UsedCarData saved = captor.getValue().get(0);
        assertEquals(0, new BigDecimal("695000").compareTo(saved.getExShowroomPrice()));
        assertNull(saved.getOnRoadLaunchingPrice());
    }

    @Test
    @SuppressWarnings("unchecked")
    void importExcel_acceptsBothExShowroomAndOnRoadPriceColumns() throws Exception {
        byte[] bytes;
        try (XSSFWorkbook workbook = new XSSFWorkbook()) {
            Sheet sheet = workbook.createSheet("Cars");
            Row header = sheet.createRow(0);
            header.createCell(0).setCellValue("Company");
            header.createCell(1).setCellValue("Model Name");
            header.createCell(2).setCellValue("Variant");
            header.createCell(3).setCellValue("Launch Year");
            header.createCell(4).setCellValue("Fuel Type");
            header.createCell(5).setCellValue("Ex Showroom Price");
            header.createCell(6).setCellValue("On-Road Launching Price");
            header.createCell(7).setCellValue("Premium / Non-Premium");

            Row r1 = sheet.createRow(1);
            r1.createCell(0).setCellValue("Hyundai");
            r1.createCell(1).setCellValue("Creta");
            r1.createCell(2).setCellValue("SX");
            r1.createCell(3).setCellValue(2024);
            r1.createCell(4).setCellValue("Diesel");
            r1.createCell(5).setCellValue(1500000);
            r1.createCell(6).setCellValue(1750000);
            r1.createCell(7).setCellValue("Non-Premium");

            ByteArrayOutputStream out = new ByteArrayOutputStream();
            workbook.write(out);
            bytes = out.toByteArray();
        }

        when(usedCarDataRepository.findRowHashByRowHashIn(anySet())).thenReturn(Set.of());

        MockMultipartFile file = new MockMultipartFile(
                "file", "cars-both-prices.xlsx",
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                bytes
        );

        ExcelImportResponse response = importService.importExcel(file);

        assertTrue(response.isSuccess());
        assertEquals(1, response.getInsertedRows());

        ArgumentCaptor<List<UsedCarData>> captor = ArgumentCaptor.forClass(List.class);
        verify(usedCarDataRepository).saveAll(captor.capture());
        UsedCarData saved = captor.getValue().get(0);
        assertEquals(0, new BigDecimal("1500000").compareTo(saved.getExShowroomPrice()));
        assertEquals(0, new BigDecimal("1750000").compareTo(saved.getOnRoadLaunchingPrice()));
    }
}
