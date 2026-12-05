package com.alejandro.mtoproduction.infrastructure.web.controller;

import com.alejandro.mtoproduction.application.dto.team.TeamResponse;
import com.alejandro.mtoproduction.application.service.TeamService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping(ProductionApiPaths.TEAMS)
@RequiredArgsConstructor
@Tag(name = "Teams")
public class TeamController {

    private final TeamService teamService;

    @Operation(summary = "List construction teams", description = "The teams of discipline CONSTRUCTION, as they arrived from "
            + "mto-resources, by code. The whole list: they are few.")
    @GetMapping
    public ResponseEntity<List<TeamResponse>> findAll(@RequestParam(required = false) Boolean active,
                                                      @RequestParam(required = false) Long executionPackageId) {
        return ResponseEntity.ok(teamService.findAll(active, executionPackageId));
    }

    @Operation(summary = "Get construction team")
    @GetMapping("/{id}")
    public ResponseEntity<TeamResponse> findById(@PathVariable UUID id) {
        return ResponseEntity.ok(teamService.findById(id));
    }
}
