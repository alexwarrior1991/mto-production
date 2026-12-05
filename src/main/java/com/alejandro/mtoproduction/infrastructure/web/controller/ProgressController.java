package com.alejandro.mtoproduction.infrastructure.web.controller;

import com.alejandro.mtoproduction.application.dto.progress.ProgressSummaryResponse;
import com.alejandro.mtoproduction.application.dto.progress.TeamPerformanceResponse;
import com.alejandro.mtoproduction.application.dto.progress.TrackMapResponse;
import com.alejandro.mtoproduction.application.dto.progress.TrackProgressResponse;
import com.alejandro.mtoproduction.application.dto.progress.TrackProgressSummaryResponse;
import com.alejandro.mtoproduction.application.service.ProgressService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;

@RestController
@RequiredArgsConstructor
@Tag(name = "Progress")
public class ProgressController {

    private final ProgressService progressService;

    @Operation(summary = "Progress by activity", description = "How much there is to do and how much is done of each activity, "
            + "against what was planned for today, and the weighted total. Of an execution package, or of the whole works without it. "
            + "Ratios are fractions from 0 to 1. Only submitted and approved reports count.")
    @GetMapping(ProductionApiPaths.PROGRESS)
    public ResponseEntity<ProgressSummaryResponse> summary(@RequestParam(required = false) Long executionPackageId) {
        return ResponseEntity.ok(progressService.summary(executionPackageId));
    }

    @Operation(summary = "Progress by track", description = "Every track with something to build; with stationId, only the tracks that "
            + "run through that station (those with a profile in it), which is how the production map shows the tracks of a station together.")
    @GetMapping(ProductionApiPaths.PROGRESS + "/tracks")
    public ResponseEntity<List<TrackProgressSummaryResponse>> byTrack(@RequestParam(required = false) Long executionPackageId,
                                                                      @RequestParam(required = false) Long stationId) {
        return ResponseEntity.ok(progressService.byTrack(executionPackageId, stationId));
    }

    @Operation(summary = "Performance by team", description = "What each team did of each activity between two dates, both included: "
            + "the quantity, in how many days and with how many person-hours.")
    @GetMapping(ProductionApiPaths.PROGRESS + "/teams")
    public ResponseEntity<List<TeamPerformanceResponse>> byTeam(
            @RequestParam(required = false) Long executionPackageId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return ResponseEntity.ok(progressService.byTeam(executionPackageId, from, to));
    }

    @Operation(summary = "Progress of a track", description = "Its elements in the physical order with the state of each activity "
            + "(done, in a draft, pending), and its wire runs with the metres of each one. What both web applications draw.")
    @GetMapping(ProductionApiPaths.TRACKS + "/{trackId}/progress")
    public ResponseEntity<TrackProgressResponse> track(@PathVariable Long trackId) {
        return ResponseEntity.ok(progressService.track(trackId));
    }

    @Operation(summary = "Production map of a track", description = "What both web applications draw, already worked out: its poles "
            + "in the physical order with the state of each of their parts (foundation, pole, cantilevers), the spans between them with "
            + "the stringing of the wire runs that cover them, its disconnectors and section insulators, and its wire runs with where "
            + "they start and end on the axis of the poles. Only submitted and approved reports count; drafts are told apart.")
    @GetMapping(ProductionApiPaths.TRACKS + "/{trackId}/map")
    public ResponseEntity<TrackMapResponse> map(@PathVariable Long trackId) {
        return ResponseEntity.ok(progressService.map(trackId));
    }
}
