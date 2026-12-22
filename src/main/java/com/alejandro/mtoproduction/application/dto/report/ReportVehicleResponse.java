package com.alejandro.mtoproduction.application.dto.report;

import java.util.UUID;

/** Un vehiculo de un parte, tal como era ese dia. */
public record ReportVehicleResponse(UUID vehicleId, String code, String name) {
}
