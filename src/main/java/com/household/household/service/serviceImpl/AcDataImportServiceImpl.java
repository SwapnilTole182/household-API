package com.household.household.service.serviceImpl;

import com.household.household.dto.response.ExcelImportResponse;
import com.household.household.entity.AcData;
import com.household.household.enums.AcType;
import com.household.household.enums.AcBrand;
import com.household.household.enums.AcInverterType;
import com.household.household.exception.ExcelImportException;
import com.household.household.repository.AcDataRepository;
import com.household.household.service.AcDataImportService;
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
public class AcDataImportServiceImpl implements AcDataImportService {

    private final AcDataRepository acDataRepository;
    private final ExcelNormalizationService excelNormalizationService;
    private final DuplicateDetectionService duplicateDetectionService;

    private static final String[] EXPECTED_HEADERS = {
            "year",
            "brand",
            "model name",
            "ac type",
            "capacity in ton",
            "inverter/non-inverter",
            "star rating",
            "launching price"
    };

    @Override
    @Transactional
    public ExcelImportResponse importExcel(MultipartFile file) {

        ExcelCellHelper.validateExcelFile(file);

        List<ExcelImportResponse.RowInfo> errors = new ArrayList<>();
        List<ExcelImportResponse.RowInfo> duplicateRowsResponse = new ArrayList<>();
        List<AcData> validRecords = new ArrayList<>();

        int totalRows = 0;
        int duplicateCount = 0;

        Set<String> excelRowHashes = new HashSet<>();
        Set<String> allGeneratedHashes = new HashSet<>();
        Map<String, Integer> hashToRowNumberMap = new HashMap<>();

        try (InputStream inputStream = file.getInputStream();
             Workbook workbook = WorkbookFactory.create(inputStream)) {

            Sheet sheet = workbook.getSheetAt(0);
            FormulaEvaluator evaluator = workbook.getCreationHelper().createFormulaEvaluator();

            //Execel Header validation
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

                    AcData acData = convertRowToEntity(row, evaluator);

                    validateData(acData);


                    //Normalize
                    acData = excelNormalizationService.normalize(acData);


                    //Generate Hash
                    String rowHash = duplicateDetectionService.generateRowHash(acData);
                    acData.setRowHash(rowHash);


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
                    validRecords.add(acData);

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
                existingDbHashes = acDataRepository.findRowHashByRowHashIn(allGeneratedHashes);
            }

            List<AcData> finalRecordsToSave = new ArrayList<>();
            for (AcData record : validRecords) {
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
                acDataRepository.saveAll(finalRecordsToSave);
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
    private AcData convertRowToEntity(Row row, FormulaEvaluator evaluator) {

        return AcData.builder()

                .year(
                        ExcelCellHelper.getIntegerValue(
                                row.getCell(0), evaluator
                        )
                )

                .brand(
                        AcBrand.fromString(ExcelCellHelper.getStringValue(
                                row.getCell(1), evaluator
                        ))
                )

                .modelName(
                        ExcelCellHelper.getStringValue(
                                row.getCell(2), evaluator
                        )
                )

                .acType(
                        parseAcType(
                                ExcelCellHelper.getStringValue(
                                        row.getCell(3), evaluator
                                )
                        )
                )

                .capacityInTon(
                        ExcelCellHelper.getBigDecimalValue(
                                row.getCell(4), evaluator
                        )
                )

                .inverterNonInverter(
                        parseInverterType(
                                ExcelCellHelper.getStringValue(
                                        row.getCell(5), evaluator
                                )
                        )
                )

                .starRating(
                        ExcelCellHelper.getIntegerValue(
                                row.getCell(6), evaluator
                        )
                )

                .launchingPrice(
                        ExcelCellHelper.getBigDecimalValue(
                                row.getCell(7), evaluator
                        )
                )

                .build();
    }

    //Data validation
    private void validateData(AcData data) {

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

        if (data.getModelName() == null ||
                data.getModelName().isBlank()) {

            throw new ExcelImportException(
                    "Model Name is required"
            );
        }

        if (data.getAcType() == null) {

            throw new ExcelImportException(
                    "AC Type is required"
            );
        }

        if (data.getCapacityInTon() == null) {

            throw new ExcelImportException(
                    "Capacity in Ton is required"
            );
        }

        if (data.getCapacityInTon().compareTo(BigDecimal.ZERO) <= 0) {
            throw new ExcelImportException(
                    "Capacity in Ton must be greater than 0"
            );
        }

        if (data.getInverterNonInverter() == null) {
            throw new ExcelImportException(
                    "Inverter/Non-Inverter Type is required"
            );
        }

        if (data.getStarRating() == null) {
            throw new ExcelImportException(
                    "Star Rating is required"
            );
        }

        if (data.getStarRating() < 1 ||
                data.getStarRating() > 5) {

            throw new ExcelImportException(
                    "Star Rating must be between 1 and 5"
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

    private AcType parseAcType(String value) {
        if (value == null) return null;
        try {
            return AcType.fromString(value);
        } catch (IllegalArgumentException e) {
            throw new ExcelImportException(e.getMessage());
        }
    }

    private AcInverterType parseInverterType(String value) {
        if (value == null) return null;
        try {
            return AcInverterType.fromString(value);
        } catch (IllegalArgumentException e) {
            throw new ExcelImportException(e.getMessage());
        }
    }
}