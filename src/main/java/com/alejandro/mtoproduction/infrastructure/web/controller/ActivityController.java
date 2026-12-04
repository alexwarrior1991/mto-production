package com.alejandro.mtoproduction.infrastructure.web.controller;

import com.alejandro.mtoproduction.application.dto.activity.ActivityResponse;
import com.alejandro.mtoproduction.application.dto.activity.ActivityUpdateRequest;
import com.alejandro.mtoproduction.application.dto.audit.EntityRevisionResponse;
import com.alejandro.mtoproduction.application.dto.common.MergePatch;
import com.alejandro.mtoproduction.application.dto.common.PageResponse;
import com.alejandro.mtoproduction.application.service.ActivityService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@Validated
@RestController
@RequestMapping(ProductionApiPaths.ACTIVITIES)
@RequiredArgsConstructor
@Tag(name = "Activities")
public class ActivityController {

    private final ActivityService activityService;

    @Operation(summary = "List activities", description = "The whole catalogue, in its order: the usual sequence of the works.")
    @GetMapping
    public ResponseEntity<List<ActivityResponse>> findAll() {
        return ResponseEntity.ok(activityService.findAll());
    }

    @Operation(summary = "Get activity", description = "By its code, which never changes.")
    @GetMapping("/{code}")
    public ResponseEntity<ActivityResponse> findByCode(@PathVariable String code) {
        return ResponseEntity.ok(activityService.findByCode(code));
    }

    @Operation(summary = "Patch activity", description = "application/merge-patch+json with the version read. Only its name, its "
            + "order, its weight in the total and whether it is active change.",
            requestBody = @io.swagger.v3.oas.annotations.parameters.RequestBody(content = @Content(mediaType = MergePatch.MEDIA_TYPE,
                    schema = @Schema(implementation = ActivityUpdateRequest.class))))
    @PatchMapping(value = "/{code}", consumes = MergePatch.MEDIA_TYPE)
    public ResponseEntity<ActivityResponse> patch(@PathVariable String code,
                                                  @Parameter(hidden = true) @Valid MergePatch<ActivityUpdateRequest> patch) {
        return ResponseEntity.ok(activityService.patch(code, patch));
    }

    @Operation(summary = "Activity change history", description = "Envers revisions, the most recent first.")
    @GetMapping("/{code}/revisions")
    public ResponseEntity<PageResponse<EntityRevisionResponse<ActivityResponse>>> revisions(@PathVariable String code,
                                                                                            @PageableDefault(size = 20) Pageable pageable) {
        return ResponseEntity.ok(activityService.findRevisions(code, pageable));
    }
}
