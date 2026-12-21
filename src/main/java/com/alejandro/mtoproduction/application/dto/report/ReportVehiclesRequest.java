package com.alejandro.mtoproduction.application.dto.report;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;
import java.util.UUID;

/**
 * Con que vehiculos se trabajo en un parte, la lista entera: la que llega sustituye a la anterior, y puede ir
 * vacia. Cada uno tiene que ser un vehiculo activo de la flota (el del equipo, o uno prestado).
 *
 * <p>Ejemplo, {@code PUT /daily-reports/{id}/vehicles}:</p>
 * <pre>{@code
 * {"vehicleIds": ["f0000000-…07", "f0000000-…02"]}
 * }</pre>
 */
public record ReportVehiclesRequest(@NotNull @Size(max = 20) List<@NotNull UUID> vehicleIds) {
}
