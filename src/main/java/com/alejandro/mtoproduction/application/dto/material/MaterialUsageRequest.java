package com.alejandro.mtoproduction.application.dto.material;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.util.UUID;

/**
 * El material gastado en un parte: un material y un almacen de {@code mto-stock}, por sus ids, y cuanto.
 *
 * <p>Ejemplo, {@code POST /daily-reports/{id}/materials}:</p>
 * <pre>{@code
 * {"materialId": "…", "warehouseId": "…", "quantity": 12.5, "notes": "Hormigon HA-25"}
 * }</pre>
 */
public record MaterialUsageRequest(
        @NotNull UUID materialId,
        @NotNull UUID warehouseId,
        @NotNull @DecimalMin(value = "0", inclusive = false) @Digits(integer = 13, fraction = 6) BigDecimal quantity,
        @Size(max = 500) String notes
) {
}
