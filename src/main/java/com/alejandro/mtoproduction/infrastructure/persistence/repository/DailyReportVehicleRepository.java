package com.alejandro.mtoproduction.infrastructure.persistence.repository;

import com.alejandro.mtoproduction.infrastructure.persistence.entity.DailyReportVehicle;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.UUID;

public interface DailyReportVehicleRepository extends JpaRepository<DailyReportVehicle, UUID> {

    /** Con que se trabajo en un parte, por codigo. */
    @Query("""
            select vehicle from DailyReportVehicle vehicle
             where vehicle.report.id = :reportId
             order by vehicle.vehicleCode, vehicle.id
            """)
    List<DailyReportVehicle> findByReport(@Param("reportId") UUID reportId);
}
