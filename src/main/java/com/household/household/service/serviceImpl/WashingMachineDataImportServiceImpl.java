package com.household.household.service.serviceImpl;

import com.household.household.dto.response.ExcelImportResponse;
import com.household.household.entity.WashingMachineData;
import com.household.household.enums.WashingMachineBrand;
import com.household.household.enums.WashingType;
import com.household.household.enums.WashingMachineLoadingType;
import com.household.household.exception.ExcelImportException;
import com.household.household.repository.WashingMachineDataRepository;
import com.household.household.service.DuplicateDetectionService;
import com.household.household.service.ExcelCellHelper;
import com.household.household.service.ExcelNormalizationService;
import com.household.household.service.WashingMachineDataImportService;
import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;
import org.apache.poi.ss.usermodel.*;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.InputStream;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class WashingMachineDataImportServiceImpl implements WashingMachineDataImportService {

    private final WashingMachineDataRepository washingMachineDataRepository;
    private final ExcelNormalizationService excelNormalizationService;
    private final DuplicateDetectionService duplicateDetectionService;

    private static final String[] EXPECTED_HEADERS = {
            "year",
            "brand",
            "model number",
            "washing type",
            "capacity (kg)",
            "loading type",
            "launching price"
    };

    @Override
    @Transactional
    public ExcelImportResponse importExcel(MultipartFile file) {

        ExcelCellHelper.validateExcelFile(file);

        List<ExcelImportResponse.RowInfo> errors = new ArrayList<>();
        List<ExcelImportResponse.RowInfo> duplicateRowsResponse = new ArrayList<>();
        List<WashingMachineData> validRecords = new ArrayList<>();

        int totalRows = 0;
        int duplicateCount = 0;

        Set<String> excelRowHashes = new HashSet<>();
        Set<String> allGeneratedHashes = new HashSet<>();
        Map<String, Integer> hashToRowNumberMap = new HashMap<>();

        try (InputStream inputStream = file.getInputStream();
             Workbook workbook = WorkbookFactory.create(inputStream)) {

            Sheet sheet = workbook.getSheetAt(0);
            FormulaEvaluator evaluator = workbook.getCreationHelper().createFormulaEvaluator();

            //Header validation
            validateHeaders(sheet, evaluator);

            //Start from row 1 because row 0 is header
            for (int i = 1; i <= sheet.getLastRowNum(); i++) {

                Row row = sheet.getRow(i);

                if (ExcelCellHelper.isEmptyRow(row, EXPECTED_HEADERS.length, evaluator)) {
                    continue;
                }

                totalRows++;
                int excelRowNumber = i + 1;

                try {

                    WashingMachineData wmData = convertRowToEntity(row, evaluator);

                    validateData(wmData);

                    //Normalize
                    wmData = excelNormalizationService.normalize(wmData);

                    //Generate Hash from normalized entity
                    String rowHash = duplicateDetectionService.generateRowHash(wmData);
                    wmData.setRowHash(rowHash);

                    //Intra-file Duplicate check
                    if (!excelRowHashes.add(rowHash)) {
                        duplicateCount++;
                        duplicateRowsResponse.add(
                                ExcelImportResponse.RowInfo.builder()
                                        .excelRowNumber(excelRowNumber)
                                        .reason("Duplicate row found within uploaded Excel file")
                                        .build()
                        );
                        continue;
                    }

                    allGeneratedHashes.add(rowHash);
                    hashToRowNumberMap.put(rowHash, excelRowNumber);
                    validRecords.add(wmData);

                } catch (Exception e) {

                    errors.add(
                            ExcelImportResponse.RowInfo.builder()
                                    .excelRowNumber(excelRowNumber)
                                    .reason(e.getMessage())
                                    .build()
                    );
                }
            }

            //Database Duplicate Check
            Set<String> existingDbHashes = new HashSet<>();
            if (!allGeneratedHashes.isEmpty()) {
                existingDbHashes = washingMachineDataRepository.findRowHashByRowHashIn(allGeneratedHashes);
            }

            List<WashingMachineData> finalRecordsToSave = new ArrayList<>();
            for (WashingMachineData record : validRecords) {
                if (existingDbHashes.contains(record.getRowHash())) {
                    duplicateCount++;
                    duplicateRowsResponse.add(
                            ExcelImportResponse.RowInfo.builder()
                                    .excelRowNumber(hashToRowNumberMap.get(record.getRowHash()))
                                    .reason("Duplicate row already exists in database")
                                    .build()
                    );
                } else {
                    finalRecordsToSave.add(record);
                }
            }

            //Save valid unique records
            if (!finalRecordsToSave.isEmpty()) {
                washingMachineDataRepository.saveAll(finalRecordsToSave);
            }

            return ExcelImportResponse.builder()
                    .success(true)
                    .message("Excel import completed successfully")
                    .totalRows(totalRows)
                    .insertedRows(finalRecordsToSave.size())
                    .duplicateRows(duplicateCount)
                    .failedRows(errors.size())
                    .duplicates(duplicateRowsResponse)
                    .errors(errors)
                    .build();

        } catch (ExcelImportException e) {

            throw e;

        } catch (Exception e) {

            throw new ExcelImportException(
                    "Failed to import Excel file: " + e.getMessage(),
                    e
            );
        }
    }

    //Header validation
    private void validateHeaders(Sheet sheet, FormulaEvaluator evaluator) {

        Row headerRow = sheet.getRow(0);

        if (headerRow == null) {

            throw new ExcelImportException(
                    "Excel header row is missing"
            );
        }

        for (int i = 0; i < EXPECTED_HEADERS.length; i++) {

            Cell cell = headerRow.getCell(i);

            String actualHeader = ExcelCellHelper.getStringValue(cell, evaluator);

            String expectedHeader = EXPECTED_HEADERS[i];

            if (actualHeader == null ||
                    !actualHeader.trim()
                            .equalsIgnoreCase(expectedHeader)) {

                throw new ExcelImportException(
                        "Invalid header at column "
                                + (i + 1)
                                + ". Expected: "
                                + expectedHeader
                                + ", Found: "
                                + actualHeader
                );
            }
        }
    }

    //Excel row -> Entity
    private WashingMachineData convertRowToEntity(Row row, FormulaEvaluator evaluator) {

        return WashingMachineData.builder()

                .year(
                        ExcelCellHelper.getIntegerValue(
                                row.getCell(0), evaluator
                        )
                )

                .brand(
                        WashingMachineBrand.fromString(ExcelCellHelper.getStringValue(
                                row.getCell(1), evaluator
                        ))
                )

                .modelNumber(
                        ExcelCellHelper.getStringValue(
                                row.getCell(2), evaluator
                        )
                )

                .washingType(
                        parseWashingType(
                                ExcelCellHelper.getStringValue(
                                        row.getCell(3), evaluator
                                )
                        )
                )

                .capacityKg(
                        ExcelCellHelper.getBigDecimalValue(
                                row.getCell(4), evaluator
                        )
                )

                .loadingType(
                        parseLoadingType(
                                ExcelCellHelper.getStringValue(
                                        row.getCell(5), evaluator
                                )
                        )
                )

                .launchingPrice(
                        ExcelCellHelper.getBigDecimalValue(
                                row.getCell(6), evaluator
                        )
                )

                .build();
    }

    //Data validation
    private void validateData(WashingMachineData data) {

        if (data.getYear() == null) {
            throw new ExcelImportException(
                    "Year is required"
            );
        }

        if (data.getBrand() == null) {

            throw new ExcelImportException(
                    "Brand is required"
            );
        }

        if (data.getModelNumber() == null ||
                data.getModelNumber().isBlank()) {

            throw new ExcelImportException(
                    "Model Number is required"
            );
        }

        if (data.getWashingType() == null) {

            throw new ExcelImportException(
                    "Washing Type is required"
            );
        }

        if (data.getCapacityKg() == null) {

            throw new ExcelImportException(
                    "Capacity (Kg) is required"
            );
        }

        if (data.getCapacityKg().compareTo(BigDecimal.ZERO) <= 0) {
            throw new ExcelImportException(
                    "Capacity (Kg) must be greater than 0"
            );
        }

        if (data.getLoadingType() == null) {
            throw new ExcelImportException(
                    "Loading Type is required"
            );
        }

        if (data.getLaunchingPrice() == null) {
            throw new ExcelImportException(
                    "Launching Price is required"
            );
        }

        if (data.getLaunchingPrice().compareTo(
                        BigDecimal.ZERO
                ) <= 0) {

            throw new ExcelImportException(
                    "Launching Price must be greater than 0"
            );
        }
    }

    private WashingType parseWashingType(String value) {
        if (value == null) return null;
        try {
            return WashingType.fromString(value);
        } catch (IllegalArgumentException e) {
            throw new ExcelImportException(e.getMessage());
        }
    }

    private WashingMachineLoadingType parseLoadingType(String value) {
        if (value == null) return null;
        try {
            return WashingMachineLoadingType.fromString(value);
        } catch (IllegalArgumentException e) {
            throw new ExcelImportException(e.getMessage());
        }
    }
}
