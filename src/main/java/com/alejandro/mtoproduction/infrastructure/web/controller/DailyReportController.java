package com.alejandro.mtoproduction.infrastructure.web.controller;

import com.alejandro.mtoproduction.application.dto.audit.EntityRevisionResponse;
import com.alejandro.mtoproduction.application.dto.common.MergePatch;
import com.alejandro.mtoproduction.application.dto.common.PageResponse;
import com.alejandro.mtoproduction.application.dto.report.DailyReportRequest;
import com.alejandro.mtoproduction.application.dto.report.DailyReportResponse;
import com.alejandro.mtoproduction.application.dto.report.DailyReportSummaryResponse;
import com.alejandro.mtoproduction.application.dto.report.DailyReportUpdateRequest;
import com.alejandro.mtoproduction.application.dto.report.ProgressEntriesRequest;
import com.alejandro.mtoproduction.application.dto.report.ProgressEntryResponse;
import com.alejandro.mtoproduction.application.dto.report.RejectRequest;
import com.alejandro.mtoproduction.application.dto.report.ReportPeopleRequest;
import com.alejandro.mtoproduction.application.dto.report.ReportVehiclesRequest;
import com.alejandro.mtoproduction.application.dto.material.MaterialUsageRequest;
import com.alejandro.mtoproduction.application.dto.material.MaterialUsageResponse;
import com.alejandro.mtoproduction.application.service.DailyReportService;
import com.alejandro.mtoproduction.application.service.MaterialUsageService;
import com.alejandro.mtoproduction.infrastructure.persistence.entity.DailyReportStatus;
import com.alejandro.mtoproduction.infrastructure.persistence.entity.WorkShift;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

@Validated
@RestController
@RequestMapping(ProductionApiPaths.DAILY_REPORTS)
@RequiredArgsConstructor
@Tag(name = "Daily Reports")
public class DailyReportController {

    static final String IDEMPOTENCY_KEY = "Idempotency-Key";

    static final String IDEMPOTENCY_KEY_DESCRIPTION = "Optional, 1 to 255 visible ASCII characters, chosen by the client. A retry with "
            + "the same key and the same body writes nothing and answers with what the first request created, as it is now; the same "
            + "key with a different body is 409 IDEM-001. Keys belong to the authenticated caller and to the operation, and are "
            + "forgotten 30 days after their first use (by default): a retry after that is a new request.";

    private final DailyReportService reportService;
    private final MaterialUsageService materialService;

    @Operation(summary = "Create daily report", description = "Of a construction team, a date and a shift, in one of the team's "
            + "execution packages. Born as a draft with the crew of the team at 8 hours each and the vehicles of the team. 409 RPT-001 when the team already has "
            + "one for that date and shift; 403 SCP-403 when the team is out of the scope of whoever writes.")
    @PostMapping
    public ResponseEntity<DailyReportResponse> create(
            @Parameter(description = IDEMPOTENCY_KEY_DESCRIPTION) @RequestHeader(name = IDEMPOTENCY_KEY, required = false) String idempotencyKey,
            @Valid @RequestBody DailyReportRequest request) {
        DailyReportResponse response = reportService.create(request, idempotencyKey);
        return ResponseEntity.created(URI.create(ProductionApiPaths.DAILY_REPORTS + "/" + response.id())).body(response);
    }

    @Operation(summary = "Patch daily report", description = "application/merge-patch+json with the version read. Only a draft.",
            requestBody = @io.swagger.v3.oas.annotations.parameters.RequestBody(content = @Content(mediaType = MergePatch.MEDIA_TYPE,
                    schema = @Schema(implementation = DailyReportUpdateRequest.class))))
    @PatchMapping(value = "/{id}", consumes = MergePatch.MEDIA_TYPE)
    public ResponseEntity<DailyReportResponse> patch(@PathVariable UUID id,
                                                     @Parameter(hidden = true) @Valid MergePatch<DailyReportUpdateRequest> patch) {
        return ResponseEntity.ok(reportService.patch(id, patch));
    }

    @Operation(summary = "Get daily report", description = "With who worked and what was done.")
    @GetMapping("/{id}")
    public ResponseEntity<DailyReportResponse> findById(@PathVariable UUID id) {
        return ResponseEntity.ok(reportService.findById(id));
    }

    @Operation(summary = "Search daily reports", description = "Without their lines: how many each has, how many people and how many "
            + "person-hours. Both ends of the dates included.")
    @GetMapping
    public ResponseEntity<PageResponse<DailyReportSummaryResponse>> search(
            @RequestParam(required = false) String search,
            @RequestParam(required = false) UUID teamId,
            @RequestParam(required = false) Long executionPackageId,
            @RequestParam(required = false) DailyReportStatus status,
            @RequestParam(required = false) WorkShift shift,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @PageableDefault(size = 20, sort = {"reportDate", "id"}, direction = Sort.Direction.DESC) Pageable pageable) {
        return ResponseEntity.ok(reportService.search(search, teamId, executionPackageId, status, shift, from, to, pageable));
    }

    @Operation(summary = "Delete daily report", description = "A draft, with its people, its vehicles and its lines.")
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable UUID id) {
        reportService.delete(id);
        return ResponseEntity.noContent().build();
    }

    @Operation(summary = "Replace who worked", description = "The whole list, which replaces the previous one. Everyone has to be of "
            + "some active construction team: the report's own, or a reinforcement from another.")
    @PutMapping("/{id}/people")
    public ResponseEntity<DailyReportResponse> replacePeople(@PathVariable UUID id, @Valid @RequestBody ReportPeopleRequest request) {
        return ResponseEntity.ok(reportService.replacePeople(id, request));
    }

    @Operation(summary = "Replace the vehicles", description = "The whole list, which replaces the previous one and may be empty. Only "
            + "on a draft (409 RPT-001), within the scope of whoever writes (403 SCP-403). Each one has to be an active vehicle of the "
            + "fleet as it arrived from mto-resources (400 otherwise): the team's own, or a borrowed one.")
    @PutMapping("/{id}/vehicles")
    public ResponseEntity<DailyReportResponse> replaceVehicles(@PathVariable UUID id, @Valid @RequestBody ReportVehiclesRequest request) {
        return ResponseEntity.ok(reportService.replaceVehicles(id, request));
    }

    @Operation(summary = "Record progress", description = "An activity on several elements at once, or some metres on a wire run. "
            + "Each line may carry a warning (the previous activity is not recorded yet): it is saved all the same. 409 PRG-001 when "
            + "an element already has that activity recorded, or the metres do not fit in the wire run.")
    @PostMapping("/{id}/entries")
    public ResponseEntity<List<ProgressEntryResponse>> addEntries(
            @PathVariable UUID id,
            @Parameter(description = IDEMPOTENCY_KEY_DESCRIPTION) @RequestHeader(name = IDEMPOTENCY_KEY, required = false) String idempotencyKey,
            @Valid @RequestBody ProgressEntriesRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(reportService.addEntries(id, request, idempotencyKey));
    }

    @Operation(summary = "Remove a progress line", description = "From a draft. With production-write: it is what whoever wrote it "
            + "does when it was a mistake.")
    @DeleteMapping("/{id}/entries/{entryId}")
    public ResponseEntity<Void> deleteEntry(@PathVariable UUID id, @PathVariable UUID entryId) {
        reportService.deleteEntry(id, entryId);
        return ResponseEntity.noContent().build();
    }

    @Operation(summary = "Submit daily report", description = "From then on what it records counts in the progress. An empty one is "
            + "submitted only with its incidents.")
    @PostMapping("/{id}/submit")
    public ResponseEntity<DailyReportResponse> submit(@PathVariable UUID id) {
        DailyReportResponse submitted = reportService.submit(id);
        if (submitted.materials().isEmpty()) {
            return ResponseEntity.ok(submitted);
        }
        // Ya enviado y confirmado: ahora, fuera de su transaccion, las salidas de almacen de su material. Lo que
        // falle queda en su linea (FAILED o REJECTED) y no deshace el envio.
        materialService.syncReport(id);
        return ResponseEntity.ok(reportService.findById(id));
    }

    @Operation(summary = "Record material used", description = "On a draft: a material and a warehouse of mto-stock, by their ids, and "
            + "how much. Nothing leaves the warehouse until the report is submitted.")
    @PostMapping("/{id}/materials")
    public ResponseEntity<MaterialUsageResponse> addMaterial(
            @PathVariable UUID id,
            @Parameter(description = IDEMPOTENCY_KEY_DESCRIPTION) @RequestHeader(name = IDEMPOTENCY_KEY, required = false) String idempotencyKey,
            @Valid @RequestBody MaterialUsageRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(materialService.add(id, request, idempotencyKey));
    }

    @Operation(summary = "Remove a material line", description = "From a draft, with production-write. 409 RPT-001 if its material "
            + "already left the warehouse (a report sent back to draft keeps what it took out).")
    @DeleteMapping("/{id}/materials/{lineId}")
    public ResponseEntity<Void> deleteMaterial(@PathVariable UUID id, @PathVariable UUID lineId) {
        materialService.delete(id, lineId);
        return ResponseEntity.noContent().build();
    }

    @Operation(summary = "Send a material line to the warehouse again", description = "For a line of a submitted or approved report whose "
            + "output is PENDING, FAILED or REJECTED. Always 200: the line says how it went (stockStatus, stockError). The output is "
            + "idempotent by its line, so repeating it never takes the material out twice.")
    @PostMapping("/{id}/materials/{lineId}/sync")
    public ResponseEntity<MaterialUsageResponse> syncMaterial(@PathVariable UUID id, @PathVariable UUID lineId) {
        return ResponseEntity.ok(materialService.sync(id, lineId));
    }

    @Operation(summary = "Approve daily report", description = "A submitted one. An approved report no longer changes.")
    @PostMapping("/{id}/approve")
    public ResponseEntity<DailyReportResponse> approve(@PathVariable UUID id) {
        return ResponseEntity.ok(reportService.approve(id));
    }

    @Operation(summary = "Reject daily report", description = "A submitted one goes back to draft with the reason, and stops "
            + "counting until it is submitted again.")
    @PostMapping("/{id}/reject")
    public ResponseEntity<DailyReportResponse> reject(@PathVariable UUID id, @Valid @RequestBody RejectRequest request) {
        return ResponseEntity.ok(reportService.reject(id, request.reason()));
    }

    @Operation(summary = "Daily report change history", description = "Envers revisions of its header, the most recent first.")
    @GetMapping("/{id}/revisions")
    public ResponseEntity<PageResponse<EntityRevisionResponse<DailyReportResponse>>> revisions(@PathVariable UUID id,
                                                                                               @PageableDefault(size = 20) Pageable pageable) {
        return ResponseEntity.ok(reportService.findRevisions(id, pageable));
    }
}
