package com.alejandro.mtoproduction.application.service;

import com.alejandro.mtoproduction.application.dto.team.FleetVehicleResponse;
import com.alejandro.mtoproduction.application.dto.team.TeamResponse;

import java.util.List;
import java.util.UUID;

/** Los equipos de construccion y la flota. Solo se leen: los escriben los eventos de {@code mto-resources}. */
public interface TeamService {

    /** Todos, por codigo; son pocos. Con {@code active} o {@code executionPackageId}, solo los que casan. */
    List<TeamResponse> findAll(Boolean active, Long executionPackageId);

    TeamResponse findById(UUID id);

    /** La flota, por codigo. Con {@code active}, solo los que casan. */
    List<FleetVehicleResponse> findVehicles(Boolean active);
}
