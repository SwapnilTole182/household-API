package com.household.household.service;

import com.household.household.exception.ExcelImportException;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.CellValue;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.FormulaEvaluator;
import org.apache.poi.ss.usermodel.Row;
import org.springframework.web.multipart.MultipartFile;

import java.math.BigDecimal;

/**
 * Shared Excel validation and cell-parsing utilities for Excel import services.
 */
public final class ExcelCellHelper {

    private ExcelCellHelper() {
    }

    /**
     * Validates that an uploaded file is present and has an .xlsx or .xls extension.
     */
    public static void validateExcelFile(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new ExcelImportException("Excel file is required");
        }

        String fileName = file.getOriginalFilename();
        if (fileName == null ||
                (!fileName.toLowerCase().endsWith(".xlsx")
                        && !fileName.toLowerCase().endsWith(".xls"))) {
            throw new ExcelImportException("Only .xlsx and .xls Excel files are allowed");
        }
    }

    /**
     * Extracts a trimmed string value from a cell, evaluating formulas if present.
     */
    public static String getStringValue(Cell cell, FormulaEvaluator evaluator) {
        if (cell == null) {
            return null;
        }

        DataFormatter formatter = new DataFormatter();
        String value = formatter.formatCellValue(cell, evaluator);

        if (value == null || value.trim().isEmpty()) {
            return null;
        }

        return value.trim();
    }

    /**
     * Extracts an Integer from a numeric, formula, or string cell.
     */
    public static Integer getIntegerValue(Cell cell, FormulaEvaluator evaluator) {
        if (cell == null) {
            return null;
        }

        if (cell.getCellType() == CellType.NUMERIC) {
            return (int) cell.getNumericCellValue();
        }

        if (cell.getCellType() == CellType.FORMULA && evaluator != null) {
            CellValue evaluated = evaluator.evaluate(cell);
            if (evaluated == null || evaluated.getCellType() == CellType.BLANK) {
                return null;
            }
            if (evaluated.getCellType() == CellType.NUMERIC) {
                return (int) evaluated.getNumberValue();
            }
            if (evaluated.getCellType() == CellType.STRING) {
                return parseIntegerString(evaluated.getStringValue());
            }
            throw new ExcelImportException("Invalid integer formula result in cell");
        }

        return parseIntegerString(getStringValue(cell, evaluator));
    }

    /**
     * Extracts a BigDecimal from a numeric, formula, or string cell.
     */
    public static BigDecimal getBigDecimalValue(Cell cell, FormulaEvaluator evaluator) {
        if (cell == null) {
            return null;
        }

        if (cell.getCellType() == CellType.NUMERIC) {
            return BigDecimal.valueOf(cell.getNumericCellValue());
        }

        if (cell.getCellType() == CellType.FORMULA && evaluator != null) {
            CellValue evaluated = evaluator.evaluate(cell);
            if (evaluated == null || evaluated.getCellType() == CellType.BLANK) {
                return null;
            }
            if (evaluated.getCellType() == CellType.NUMERIC) {
                return BigDecimal.valueOf(evaluated.getNumberValue());
            }
            if (evaluated.getCellType() == CellType.STRING) {
                return parseBigDecimalString(evaluated.getStringValue());
            }
            throw new ExcelImportException("Invalid decimal formula result in cell");
        }

        return parseBigDecimalString(getStringValue(cell, evaluator));
    }

    /**
     * Returns true if the row is null or all expected columns are blank.
     */
    public static boolean isEmptyRow(Row row, int columnCount, FormulaEvaluator evaluator) {
        if (row == null) {
            return true;
        }

        for (int i = 0; i < columnCount; i++) {
            String value = getStringValue(row.getCell(i), evaluator);
            if (value != null && !value.isBlank()) {
                return false;
            }
        }

        return true;
    }

    private static Integer parseIntegerString(String rawValue) {
        if (rawValue == null || rawValue.trim().isEmpty()) {
            return null;
        }
        String value = rawValue.trim();
        try {
            return (int) Double.parseDouble(value);
        } catch (NumberFormatException e) {
            throw new ExcelImportException("Invalid integer value: " + value);
        }
    }

    private static BigDecimal parseBigDecimalString(String rawValue) {
        if (rawValue == null || rawValue.trim().isEmpty()) {
            return null;
        }
        String value = rawValue.trim().replace(",", "");
        try {
            return new BigDecimal(value);
        } catch (NumberFormatException e) {
            throw new ExcelImportException("Invalid decimal value: " + value);
        }
    }
}
