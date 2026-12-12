package com.alejandro.mtoproduction.infrastructure.persistence.repository;

import com.alejandro.mtoproduction.infrastructure.persistence.entity.DailyReportStatus;
import com.alejandro.mtoproduction.infrastructure.persistence.entity.MaterialSyncStatus;
import com.alejandro.mtoproduction.infrastructure.persistence.entity.MaterialUsage;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public interface MaterialUsageRepository extends JpaRepository<MaterialUsage, UUID> {

    /** Las lineas de material de un parte, en el orden en que se apuntaron. */
    @Query("select usage from MaterialUsage usage where usage.report.id = :reportId order by usage.createdAt, usage.id")
    List<MaterialUsage> findByReport(@Param("reportId") UUID reportId);

    /** Lo justo de una linea para reintentarla: ella y su parte. */
    interface LineRef {
        UUID getId();

        UUID getReportId();
    }

    /**
     * Las lineas que esperan al almacen: sin pedir o sin respuesta de un parte que ya no es un borrador, y las
     * que estan en duda (sin respuesta y con su proyecto: su salida se pidio) de un borrador, que hay que
     * confirmar aunque el parte se devolviera; y que ni ellas ni su parte han cambiado desde
     * {@code unchangedSince} (un parte recien enviado tiene su pasada en marcha). Los estados van como
     * parametros: un literal de enumerado contra una columna de tipo enumerado de PostgreSQL se convierte a un
     * tipo que no existe.
     */
    @Query("""
            select usage.id as id, usage.report.id as reportId from MaterialUsage usage
            where usage.updatedAt < :unchangedSince and usage.report.updatedAt < :unchangedSince
              and ((usage.report.status <> :draft and (usage.stockStatus = :pending or usage.stockStatus = :failed))
                or (usage.report.status = :draft and usage.stockStatus = :failed and usage.stockProjectId is not null))
            """)
    List<LineRef> findRefsWaitingForStock(@Param("pending") MaterialSyncStatus pending, @Param("failed") MaterialSyncStatus failed,
                                          @Param("draft") DailyReportStatus draft, @Param("unchangedSince") Instant unchangedSince);
}
