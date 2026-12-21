package com.alejandro.mtoproduction.infrastructure.web.controller;

import com.alejandro.mtoproduction.application.dto.team.FleetVehicleResponse;
import com.alejandro.mtoproduction.application.service.TeamService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping(ProductionApiPaths.VEHICLES)
@RequiredArgsConstructor
@Tag(name = "Vehicles")
public class VehicleController {

    private final TeamService teamService;

    @Operation(summary = "List fleet vehicles", description = "The vehicles of the fleet, as they arrived from mto-resources, by code: "
            + "the ones a daily report can name are the active ones. The whole list.")
    @GetMapping
    public ResponseEntity<List<FleetVehicleResponse>> findAll(@RequestParam(required = false) Boolean active) {
        return ResponseEntity.ok(teamService.findVehicles(active));
    }
}
