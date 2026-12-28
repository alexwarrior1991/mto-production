package com.alejandro.mtoproduction.infrastructure.web.controller;

import com.alejandro.mtoproduction.infrastructure.persistence.entity.WireSystem;
import com.alejandro.mtoproduction.application.dto.audit.EntityRevisionResponse;
import com.alejandro.mtoproduction.application.dto.common.MergePatch;
import com.alejandro.mtoproduction.application.dto.common.PageResponse;
import com.alejandro.mtoproduction.application.dto.wirerun.WireRunProposal;
import com.alejandro.mtoproduction.application.dto.wirerun.WireRunRequest;
import com.alejandro.mtoproduction.application.dto.wirerun.WireRunResponse;
import com.alejandro.mtoproduction.application.dto.wirerun.WireRunUpdateRequest;
import com.alejandro.mtoproduction.application.dto.wirerun.WireRunsFromProposalsRequest;
import com.alejandro.mtoproduction.application.dto.wirerun.WireRunsFromProposalsResponse;
import com.alejandro.mtoproduction.application.service.WireRunService;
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
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;
import java.util.List;
import java.util.UUID;

@Validated
@RestController
@RequestMapping(ProductionApiPaths.WIRE_RUNS)
@RequiredArgsConstructor
@Tag(name = "Wire Runs")
public class WireRunController {

    private final WireRunService wireRunService;

    @Operation(summary = "Create wire run", description = "A tension length: the stretch of wire between two anchorages of a track. "
            + "Without lengthM it is the distance between its two kp.")
    @PostMapping
    public ResponseEntity<WireRunResponse> create(@Valid @RequestBody WireRunRequest request) {
        WireRunResponse response = wireRunService.create(request);
        return ResponseEntity.created(URI.create(ProductionApiPaths.WIRE_RUNS + "/" + response.id())).body(response);
    }

    @Operation(summary = "Patch wire run", description = "application/merge-patch+json with the version read; null empties the notes.",
            requestBody = @io.swagger.v3.oas.annotations.parameters.RequestBody(content = @Content(mediaType = MergePatch.MEDIA_TYPE,
                    schema = @Schema(implementation = WireRunUpdateRequest.class))))
    @PatchMapping(value = "/{id}", consumes = MergePatch.MEDIA_TYPE)
    public ResponseEntity<WireRunResponse> patch(@PathVariable UUID id,
                                                 @Parameter(hidden = true) @Valid MergePatch<WireRunUpdateRequest> patch) {
        return ResponseEntity.ok(wireRunService.patch(id, patch));
    }

    @Operation(summary = "Get wire run")
    @GetMapping("/{id}")
    public ResponseEntity<WireRunResponse> findById(@PathVariable UUID id) {
        return ResponseEntity.ok(wireRunService.findById(id));
    }

    @Operation(summary = "Search wire runs")
    @GetMapping
    public ResponseEntity<PageResponse<WireRunResponse>> search(
            @RequestParam(required = false) String search,
            @RequestParam(required = false) Long trackId,
            @RequestParam(required = false) Boolean enabled,
            @PageableDefault(size = 50, sort = {"trackId", "startKp", "id"}, direction = Sort.Direction.ASC) Pageable pageable) {
        return ResponseEntity.ok(wireRunService.search(search, trackId, enabled, pageable));
    }

    @Operation(summary = "Propose the wire runs of a track", description = "One between every two consecutive profiles with an "
            + "anchorage, in the physical order of the track. Nothing is saved: review them and create the ones that are right. "
            + "With anchorageCode only the profiles whose anchorage codes contain it count. On a track with rigid catenary "
            + "its stretches are proposed from overlap to overlap, as RIGID; system says what the other proposals are "
            + "(FLEXIBLE by default, or TRAMWAY; any system with an anchorageCode).")
    @GetMapping("/proposals")
    public ResponseEntity<List<WireRunProposal>> propose(@RequestParam Long trackId,
                                                         @RequestParam(required = false) String anchorageCode,
                                                         @RequestParam(required = false) WireSystem system) {
        return ResponseEntity.ok(wireRunService.propose(trackId, anchorageCode, system));
    }

    @Operation(summary = "Create the proposed wire runs of some tracks", description = "Only of tracks without a catenary wire run yet. The "
            + "proposals with a warning are not created: they come back to be reviewed.")
    @PostMapping("/proposals")
    public ResponseEntity<WireRunsFromProposalsResponse> createFromProposals(@Valid @RequestBody WireRunsFromProposalsRequest request) {
        return ResponseEntity.ok(wireRunService.createFromProposals(request));
    }

    @Operation(summary = "Delete wire run", description = "409 when progress has been recorded on it: disable it instead.")
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable UUID id) {
        wireRunService.delete(id);
        return ResponseEntity.noContent().build();
    }

    @Operation(summary = "Wire run change history", description = "Envers revisions, the most recent first.")
    @GetMapping("/{id}/revisions")
    public ResponseEntity<PageResponse<EntityRevisionResponse<WireRunResponse>>> revisions(@PathVariable UUID id,
                                                                                           @PageableDefault(size = 20) Pageable pageable) {
        return ResponseEntity.ok(wireRunService.findRevisions(id, pageable));
    }
}
