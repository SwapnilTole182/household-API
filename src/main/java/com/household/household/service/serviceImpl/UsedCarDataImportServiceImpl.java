package com.household.household.service.serviceImpl;

import com.household.household.dto.response.ExcelImportResponse;
import com.household.household.entity.UsedCarData;
import com.household.household.enums.CarCompany;
import com.household.household.enums.CarFuelType;
import com.household.household.enums.CarPremiumStatus;
import com.household.household.exception.ExcelImportException;
import com.household.household.repository.UsedCarDataRepository;
import com.household.household.service.UsedCarDataImportService;
import com.household.household.service.ExcelCellHelper;
import com.household.household.service.ExcelNormalizationService;
import com.household.household.service.DuplicateDetectionService;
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
public class UsedCarDataImportServiceImpl implements UsedCarDataImportService {

    private final UsedCarDataRepository usedCarDataRepository;
    private final ExcelNormalizationService excelNormalizationService;
    private final DuplicateDetectionService duplicateDetectionService;

    private static final String[] EXPECTED_HEADERS = {
            "company",
            "model name",
            "variant",
            "launch year",
            "fuel type",
            "on-road launching price",
            "premium / non-premium"
    };

    @Override
    @Transactional
    public ExcelImportResponse importExcel(MultipartFile file) {

        ExcelCellHelper.validateExcelFile(file);

        List<ExcelImportResponse.RowInfo> errors = new ArrayList<>();
        List<ExcelImportResponse.RowInfo> duplicateRowsResponse = new ArrayList<>();
        List<UsedCarData> validRecords = new ArrayList<>();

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

                    UsedCarData usedCarData = convertRowToEntity(row, evaluator);

                    validateData(usedCarData);

                    //Normalize
                    usedCarData = excelNormalizationService.normalize(usedCarData);

                    //Generate Hash
                    String rowHash = duplicateDetectionService.generateRowHash(usedCarData);
                    usedCarData.setRowHash(rowHash);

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
                    validRecords.add(usedCarData);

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
                existingDbHashes = usedCarDataRepository.findRowHashByRowHashIn(allGeneratedHashes);
            }

            List<UsedCarData> finalRecordsToSave = new ArrayList<>();
            for (UsedCarData record : validRecords) {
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
                usedCarDataRepository.saveAll(finalRecordsToSave);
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

            boolean matches = actualHeader != null && actualHeader.trim().equalsIgnoreCase(expectedHeader);
            if (!matches && "on-road launching price".equalsIgnoreCase(expectedHeader) && actualHeader != null) {
                String cleanHeader = actualHeader.trim().toLowerCase();
                matches = cleanHeader.equals("on road launching price") || cleanHeader.equals("launching price");
            }

            if (!matches) {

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
    private UsedCarData convertRowToEntity(Row row, FormulaEvaluator evaluator) {

        return UsedCarData.builder()
                .company(
                        parseCarCompany(ExcelCellHelper.getStringValue(
                                row.getCell(0), evaluator
                        ))
                )
                .modelName(
                        ExcelCellHelper.getStringValue(
                                row.getCell(1), evaluator
                        )
                )
                .variant(
                        ExcelCellHelper.getStringValue(
                                row.getCell(2), evaluator
                        )
                )
                .launchYear(
                        ExcelCellHelper.getIntegerValue(
                                row.getCell(3), evaluator
                        )
                )
                .fuelType(
                        parseFuelType(ExcelCellHelper.getStringValue(
                                row.getCell(4), evaluator
                        ))
                )
                .onRoadLaunchingPrice(
                        ExcelCellHelper.getBigDecimalValue(
                                row.getCell(5), evaluator
                        )
                )
                .premiumStatus(
                        parsePremiumStatus(ExcelCellHelper.getStringValue(
                                row.getCell(6), evaluator
                        ))
                )
                .build();
    }

    //Data validation
    private void validateData(UsedCarData data) {

        if (data.getCompany() == null) {
            throw new ExcelImportException(
                    "Company is required"
            );
        }

        if (data.getModelName() == null ||
                data.getModelName().isBlank()) {
            throw new ExcelImportException(
                    "Model Name is required"
            );
        }

        if (data.getVariant() == null ||
                data.getVariant().isBlank()) {
            throw new ExcelImportException(
                    "Variant is required"
            );
        }

        if (data.getLaunchYear() == null) {
            throw new ExcelImportException(
                    "Launch Year is required"
            );
        }

        if (data.getFuelType() == null) {
            throw new ExcelImportException(
                    "Fuel Type is required"
            );
        }

        if (data.getOnRoadLaunchingPrice() == null) {
            throw new ExcelImportException(
                    "On-Road Launching Price is required"
            );
        }

        if (data.getOnRoadLaunchingPrice().compareTo(
                        BigDecimal.ZERO
                ) <= 0) {
            throw new ExcelImportException(
                    "On-Road Launching Price must be greater than 0"
            );
        }

        if (data.getPremiumStatus() == null) {
            throw new ExcelImportException(
                    "Premium / Non-Premium status is required"
            );
        }
    }

    private CarCompany parseCarCompany(String value) {
        if (value == null) return null;
        try {
            return CarCompany.fromString(value);
        } catch (IllegalArgumentException e) {
            throw new ExcelImportException(e.getMessage());
        }
    }

    private CarFuelType parseFuelType(String value) {
        if (value == null) return null;
        try {
            return CarFuelType.fromString(value);
        } catch (IllegalArgumentException e) {
            throw new ExcelImportException(e.getMessage());
        }
    }

    private CarPremiumStatus parsePremiumStatus(String value) {
        if (value == null) return null;
        try {
            return CarPremiumStatus.fromString(value);
        } catch (IllegalArgumentException e) {
            throw new ExcelImportException(e.getMessage());
        }
    }
}
