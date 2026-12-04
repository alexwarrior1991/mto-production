package com.alejandro.mtoproduction.infrastructure.persistence.repository;

import com.alejandro.mtoproduction.infrastructure.persistence.entity.DailyReport;
import com.alejandro.mtoproduction.infrastructure.persistence.entity.WorkShift;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;

public interface DailyReportRepository extends JpaRepository<DailyReport, UUID>, JpaSpecificationExecutor<DailyReport> {

    /** El siguiente numero de parte, de su secuencia: nunca de {@code MAX + 1}. */
    @Query(value = "select nextval('daily_report_code_seq')", nativeQuery = true)
    long nextCodeNumber();

    @Query("select report from DailyReport report where report.team.id = :teamId and report.reportDate = :reportDate and report.shift = :shift")
    Optional<DailyReport> findByTeamAndDateAndShift(@Param("teamId") UUID teamId, @Param("reportDate") LocalDate reportDate,
                                                    @Param("shift") WorkShift shift);

    /**
     * El parte con su fila bloqueada: toda escritura sobre un parte (sus datos, sus personas, sus lineas, sus
     * transiciones) empieza por aqui, para que enviar y anadir una linea a la vez vayan una detras de otra.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select report from DailyReport report where report.id = :id")
    Optional<DailyReport> findByIdForUpdate(@Param("id") UUID id);
}
