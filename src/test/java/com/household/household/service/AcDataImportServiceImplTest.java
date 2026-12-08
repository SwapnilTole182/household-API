package com.household.household.service;

import com.household.household.dto.response.ExcelImportResponse;
import com.household.household.repository.AcDataRepository;
import com.household.household.service.serviceImpl.AcDataImportServiceImpl;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;

import java.io.ByteArrayOutputStream;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anySet;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AcDataImportServiceImplTest {

    @Mock
    private AcDataRepository acDataRepository;

    private AcDataImportServiceImpl importService;

    @BeforeEach
    void setUp() {
        importService = new AcDataImportServiceImpl(
                acDataRepository,
                new ExcelNormalizationService(),
                new DuplicateDetectionService()
        );
    }

    @Test
    void importExcel_rejectsStarRatingZeroAndNullRequiredFields_andEvaluatesFormulas() throws Exception {
        byte[] bytes;
        try (XSSFWorkbook workbook = new XSSFWorkbook()) {
            Sheet sheet = workbook.createSheet("AC");
            Row header = sheet.createRow(0);
            header.createCell(0).setCellValue("Year");
            header.createCell(1).setCellValue("Brand");
            header.createCell(2).setCellValue("Model Name");
            header.createCell(3).setCellValue("Ac Type");
            header.createCell(4).setCellValue("Capacity in Ton");
            header.createCell(5).setCellValue("Inverter/Non-Inverter");
            header.createCell(6).setCellValue("Star Rating");
            header.createCell(7).setCellValue("Launching Price");

            // Row 1: valid with formula price
            Row r1 = sheet.createRow(1);
            r1.createCell(0).setCellValue(2024);
            r1.createCell(1).setCellValue("LG");
            r1.createCell(2).setCellValue("Dual Cool");
            r1.createCell(3).setCellValue("Split");
            r1.createCell(4).setCellValue(1.5);
            r1.createCell(5).setCellValue("Inverter");
            r1.createCell(6).setCellValue(5);
            r1.createCell(7).setCellFormula("40000+5000");

            // Row 2: star rating 0 -> invalid
            Row r2 = sheet.createRow(2);
            r2.createCell(0).setCellValue(2024);
            r2.createCell(1).setCellValue("LG");
            r2.createCell(2).setCellValue("Zero Star");
            r2.createCell(3).setCellValue("Split");
            r2.createCell(4).setCellValue(1.5);
            r2.createCell(5).setCellValue("Inverter");
            r2.createCell(6).setCellValue(0);
            r2.createCell(7).setCellValue(35000);

            // Row 3: missing launching price -> invalid
            Row r3 = sheet.createRow(3);
            r3.createCell(0).setCellValue(2024);
            r3.createCell(1).setCellValue("Voltas");
            r3.createCell(2).setCellValue("No Price");
            r3.createCell(3).setCellValue("Window");
            r3.createCell(4).setCellValue(1.5);
            r3.createCell(5).setCellValue("Non-Inverter");
            r3.createCell(6).setCellValue(3);

            ByteArrayOutputStream out = new ByteArrayOutputStream();
            workbook.write(out);
            bytes = out.toByteArray();
        }

        when(acDataRepository.findRowHashByRowHashIn(anySet())).thenReturn(Set.of());

        MockMultipartFile file = new MockMultipartFile(
                "file", "ac.xlsx",
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                bytes
        );

        ExcelImportResponse response = importService.importExcel(file);

        assertEquals(3, response.getTotalRows());
        assertEquals(1, response.getInsertedRows());
        assertEquals(2, response.getFailedRows());
        assertTrue(response.getErrors().stream().anyMatch(e -> e.getReason().contains("Star Rating")));
        assertTrue(response.getErrors().stream().anyMatch(e -> e.getReason().contains("Launching Price is required")));
        verify(acDataRepository, times(1)).saveAll(any());
    }
}
