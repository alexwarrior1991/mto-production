package com.alejandro.mtoproduction.infrastructure.web.controller;

import com.alejandro.mtoproduction.application.dto.target.TargetRequest;
import com.alejandro.mtoproduction.application.dto.target.TargetResponse;
import com.alejandro.mtoproduction.application.service.TargetService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@Validated
@RestController
@RequestMapping(ProductionApiPaths.TARGETS)
@RequiredArgsConstructor
@Tag(name = "Targets")
public class TargetController {

    private final TargetService targetService;

    @Operation(summary = "List targets", description = "The planned start and end of each activity in each execution package; of one "
            + "package with executionPackageId. The whole list.")
    @GetMapping
    public ResponseEntity<List<TargetResponse>> findAll(@RequestParam(required = false) Long executionPackageId) {
        return ResponseEntity.ok(targetService.findAll(executionPackageId));
    }

    @Operation(summary = "Set target", description = "Creates or replaces the target of that activity in that package. With the "
            + "version read when it already exists.")
    @PutMapping("/{executionPackageId}/{activityCode}")
    public ResponseEntity<TargetResponse> put(@PathVariable Long executionPackageId, @PathVariable String activityCode,
                                              @Valid @RequestBody TargetRequest request) {
        return ResponseEntity.ok(targetService.put(executionPackageId, activityCode, request));
    }

    @Operation(summary = "Remove target", description = "The activity is left without a plan in that package.")
    @DeleteMapping("/{executionPackageId}/{activityCode}")
    public ResponseEntity<Void> delete(@PathVariable Long executionPackageId, @PathVariable String activityCode) {
        targetService.delete(executionPackageId, activityCode);
        return ResponseEntity.noContent().build();
    }
}
