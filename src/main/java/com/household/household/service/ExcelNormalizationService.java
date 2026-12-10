package com.household.household.service;

import com.household.household.entity.AcData;
import com.household.household.entity.UsedCarData;
import com.household.household.entity.WashingMachineData;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;

@Service
public class ExcelNormalizationService {

    public AcData normalize(AcData data) {
        if (data == null) {
            return null;
        }


        data.setModelName(normalizeString(data.getModelName()));
        data.setCapacityInTon(normalizeNumeric(data.getCapacityInTon()));
        data.setLaunchingPrice(normalizeNumeric(data.getLaunchingPrice()));

        return data;
    }

    public UsedCarData normalize(UsedCarData data) {
        if (data == null) {
            return null;
        }

        data.setModelName(normalizeString(data.getModelName()));
        data.setVariant(normalizeString(data.getVariant()));
        data.setOnRoadLaunchingPrice(normalizeNumeric(data.getOnRoadLaunchingPrice()));
        data.setExShowroomPrice(normalizeNumeric(data.getExShowroomPrice()));

        return data;
    }

    /**
     * Normalizes string and numeric fields on an imported WashingMachineData row.
     */
    public WashingMachineData normalize(WashingMachineData data) {
        if (data == null) {
            return null;
        }

        data.setModelNumber(normalizeString(data.getModelNumber()));
        data.setCapacityKg(normalizeNumeric(data.getCapacityKg()));
        data.setLaunchingPrice(normalizeNumeric(data.getLaunchingPrice()));

        return data;
    }

    private String normalizeString(String value) {
        if (value == null) {
            return null;
        }
        return value.trim();
    }

    private BigDecimal normalizeNumeric(BigDecimal value) {
        if (value == null) {
            return null;
        }
        if (value.compareTo(BigDecimal.ZERO) == 0) {
            return BigDecimal.ZERO;
        }
        return value.stripTrailingZeros();
    }
}
