package com.alejandro.mtoproduction.application.service;

import com.alejandro.mtoproduction.application.dto.audit.EntityRevisionResponse;
import com.alejandro.mtoproduction.application.dto.common.MergePatch;
import com.alejandro.mtoproduction.application.dto.common.PageResponse;
import com.alejandro.mtoproduction.application.dto.report.DailyReportRequest;
import com.alejandro.mtoproduction.application.dto.report.DailyReportResponse;
import com.alejandro.mtoproduction.application.dto.report.DailyReportSummaryResponse;
import com.alejandro.mtoproduction.application.dto.report.DailyReportUpdateRequest;
import com.alejandro.mtoproduction.application.dto.report.ProgressEntriesRequest;
import com.alejandro.mtoproduction.application.dto.report.ProgressEntryResponse;
import com.alejandro.mtoproduction.application.dto.report.ReportPeopleRequest;
import com.alejandro.mtoproduction.application.dto.report.ReportVehiclesRequest;
import com.alejandro.mtoproduction.infrastructure.persistence.entity.DailyReportStatus;
import com.alejandro.mtoproduction.infrastructure.persistence.entity.WorkShift;
import org.springframework.data.domain.Pageable;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/** Los partes diarios: lo que hizo un equipo de construccion en una fecha y un turno. */
public interface DailyReportService {

    DailyReportResponse create(DailyReportRequest request);

    /**
     * Crea el parte una sola vez por {@code idempotencyKey} (la cabecera {@code Idempotency-Key}; {@code null}, sin
     * ella): un reintento con la misma clave y el mismo cuerpo devuelve el que se creo, tal como esta ahora.
     */
    DailyReportResponse create(DailyReportRequest request, String idempotencyKey);

    DailyReportResponse patch(UUID id, MergePatch<DailyReportUpdateRequest> patch);

    /** Borra un parte en borrador, con sus personas, sus vehiculos y sus lineas. */
    void delete(UUID id);

    DailyReportResponse findById(UUID id);

    PageResponse<DailyReportSummaryResponse> search(String search, UUID teamId, Long executionPackageId, DailyReportStatus status,
                                                    WorkShift shift, LocalDate from, LocalDate to, Pageable pageable);

    /** Quien trabajo: la lista entera, que sustituye a la anterior. */
    DailyReportResponse replacePeople(UUID id, ReportPeopleRequest request);

    /** Con que vehiculos se trabajo: la lista entera, que sustituye a la anterior y puede ir vacia. */
    DailyReportResponse replaceVehicles(UUID id, ReportVehiclesRequest request);

    /** Registra una actividad sobre varios elementos, o unos metros sobre un canton. Cada linea trae su aviso, si lo hay. */
    List<ProgressEntryResponse> addEntries(UUID id, ProgressEntriesRequest request);

    /** Registra el avance una sola vez por {@code idempotencyKey}: un reintento devuelve las lineas que creo y siguen en el parte. */
    List<ProgressEntryResponse> addEntries(UUID id, ProgressEntriesRequest request, String idempotencyKey);

    void deleteEntry(UUID id, UUID entryId);

    DailyReportResponse submit(UUID id);

    DailyReportResponse approve(UUID id);

    DailyReportResponse reject(UUID id, String reason);

    PageResponse<EntityRevisionResponse<DailyReportResponse>> findRevisions(UUID id, Pageable pageable);
}
