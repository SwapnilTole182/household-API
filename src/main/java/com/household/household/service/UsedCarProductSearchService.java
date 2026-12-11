package com.household.household.service;

import com.household.household.dto.response.UsedCarProductResponse;

public interface UsedCarProductSearchService {

    default UsedCarProductResponse searchProduct(String company, String modelName, String variant, String fuelType) {
        return searchProduct(company, modelName, variant, fuelType, null);
    }

    UsedCarProductResponse searchProduct(String company, String modelName, String variant, String fuelType, Integer launchYear);
}
