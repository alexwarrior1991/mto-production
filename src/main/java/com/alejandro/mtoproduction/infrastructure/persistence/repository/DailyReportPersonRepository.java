package com.alejandro.mtoproduction.infrastructure.persistence.repository;

import com.alejandro.mtoproduction.infrastructure.persistence.entity.DailyReportPerson;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.UUID;

public interface DailyReportPersonRepository extends JpaRepository<DailyReportPerson, UUID> {

    /** Quien trabajo en un parte: el jefe primero, luego sus linemen y los refuerzos, por nombre. */
    @Query("""
            select person from DailyReportPerson person
             where person.report.id = :reportId
             order by case person.role
                          when com.alejandro.mtoproduction.infrastructure.persistence.entity.ReportPersonRole.LEADER then 0
                          when com.alejandro.mtoproduction.infrastructure.persistence.entity.ReportPersonRole.LINEMAN then 1
                          else 2 end,
                      person.fullName, person.id
            """)
    List<DailyReportPerson> findByReport(@Param("reportId") UUID reportId);
}
