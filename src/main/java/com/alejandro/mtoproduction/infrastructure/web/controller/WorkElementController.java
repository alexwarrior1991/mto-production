package com.alejandro.mtoproduction.infrastructure.web.controller;

import com.alejandro.mtoproduction.application.dto.common.PageResponse;
import com.alejandro.mtoproduction.application.dto.element.WorkElementResponse;
import com.alejandro.mtoproduction.application.service.WorkElementService;
import com.alejandro.mtoproduction.infrastructure.persistence.entity.WorkElementType;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping(ProductionApiPaths.ELEMENTS)
@RequiredArgsConstructor
@Tag(name = "Elements")
public class WorkElementController {

    private final WorkElementService elementService;

    @Operation(summary = "Search elements", description = "What there is to build, as it arrived from mto-configuration: profiles, "
            + "cantilevers, disconnectors and section insulators. By default in the physical order of their track.")
    @GetMapping
    public ResponseEntity<PageResponse<WorkElementResponse>> search(
            @RequestParam(required = false) String search,
            @RequestParam(required = false) WorkElementType type,
            @RequestParam(required = false) Long trackId,
            @RequestParam(required = false) Long executionPackageId,
            @RequestParam(required = false) Boolean enabled,
            @PageableDefault(size = 50, sort = {"trackId", "orderInTrack", "kp", "id"}, direction = Sort.Direction.ASC) Pageable pageable) {
        return ResponseEntity.ok(elementService.search(search, type, trackId, executionPackageId, enabled, pageable));
    }

    @Operation(summary = "Get element")
    @GetMapping("/{id}")
    public ResponseEntity<WorkElementResponse> findById(@PathVariable UUID id) {
        return ResponseEntity.ok(elementService.findById(id));
    }
}
