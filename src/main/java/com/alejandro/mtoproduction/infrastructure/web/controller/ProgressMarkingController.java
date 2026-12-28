package com.alejandro.mtoproduction.infrastructure.web.controller;

import com.alejandro.mtoproduction.application.dto.common.PageResponse;
import com.alejandro.mtoproduction.application.dto.marking.MarkingRequest;
import com.alejandro.mtoproduction.application.dto.marking.MarkingResponse;
import com.alejandro.mtoproduction.application.dto.marking.MarkingResultResponse;
import com.alejandro.mtoproduction.application.dto.marking.MarkingStatusResponse;
import com.alejandro.mtoproduction.application.service.ProgressMarkingService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping(ProductionApiPaths.MARKINGS)
@RequiredArgsConstructor
@Tag(name = "Progress markings")
public class ProgressMarkingController {

    private final ProgressMarkingService service;

    @Operation(summary = "What can be marked by hand", description = "Of each activity with something to do in those tracks of the "
            + "package (all of them without trackId): the total, what counts, what is in a draft report, what of it was marked by hand "
            + "and what is missing. And the tracks without a catenary wire run, whose stringing cannot be marked yet.")
    @GetMapping("/status")
    public ResponseEntity<MarkingStatusResponse> status(@RequestParam Long executionPackageId,
                                                        @RequestParam(name = "trackId", required = false) List<Long> trackIds) {
        return ResponseEntity.ok(service.status(executionPackageId, trackIds));
    }

    @Operation(summary = "Mark progress by hand", description = "What was already done before this application, without a daily report. "
            + "Marks what is missing of those activities: on whole tracks, or only on the elements and wire runs said (a pole stands for "
            + "its cantilevers and its disconnectors too). What is in a report, even a draft, is left as it is and told apart. It counts at "
            + "once, belongs to no team and publishes no milestone. Asking for it twice marks nothing the second time.")
    @PostMapping
    public ResponseEntity<MarkingResultResponse> mark(@Valid @RequestBody MarkingRequest request) {
        return ResponseEntity.ok(service.mark(request));
    }

    @Operation(summary = "Clear what was marked by hand", description = "On the elements and wire runs said. What is in a daily report "
            + "stays: it is changed in its report.")
    @PostMapping("/clear")
    public ResponseEntity<MarkingResultResponse> clear(@Valid @RequestBody MarkingRequest request) {
        return ResponseEntity.ok(service.clear(request));
    }

    @Operation(summary = "List markings", description = "The most recent first; the order cannot be chosen.")
    @GetMapping
    public ResponseEntity<PageResponse<MarkingResponse>> findAll(@RequestParam(required = false) Long executionPackageId,
                                                                 @PageableDefault(size = 20) Pageable pageable) {
        return ResponseEntity.ok(service.findAll(executionPackageId, PageRequest.of(pageable.getPageNumber(), pageable.getPageSize())));
    }

    @Operation(summary = "Undo a marking", description = "Removes what is left of it; the marking stays in the list with who undid it. "
            + "409 when it is already undone.")
    @PostMapping("/{id}/undo")
    public ResponseEntity<MarkingResponse> undo(@PathVariable UUID id) {
        return ResponseEntity.ok(service.undo(id));
    }
}
