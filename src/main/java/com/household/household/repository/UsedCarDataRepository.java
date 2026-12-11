package com.household.household.repository;

import com.household.household.entity.UsedCarData;
import com.household.household.enums.CarCompany;
import com.household.household.enums.CarFuelType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.Set;

@Repository
public interface UsedCarDataRepository extends JpaRepository<UsedCarData, Long> {

    @Query("SELECT u.rowHash FROM UsedCarData u WHERE u.rowHash IN :hashes")
    Set<String> findRowHashByRowHashIn(@Param("hashes") Set<String> hashes);

    Optional<UsedCarData> findFirstByCompanyAndModelNameIgnoreCaseAndVariantIgnoreCaseAndFuelTypeOrderByLaunchYearDesc(
            CarCompany company, String modelName, String variant, CarFuelType fuelType);

    Optional<UsedCarData> findFirstByCompanyAndModelNameIgnoreCaseAndVariantIgnoreCaseAndFuelTypeAndLaunchYear(
            CarCompany company, String modelName, String variant, CarFuelType fuelType, Integer launchYear);
}
