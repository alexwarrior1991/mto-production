package com.alejandro.mtoproduction.application.dto.report;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;

import java.util.List;

/**
 * Quien trabajo en un parte, la lista entera: la que llega sustituye a la anterior. Cada persona tiene que
 * ser de algun equipo de construccion activo (la del parte, o un refuerzo de otro).
 *
 * <p>Ejemplo, {@code PUT /daily-reports/{id}/people}:</p>
 * <pre>{@code
 * {"people": [{"personId": "c0000000-…03", "hours": 8}, {"personId": "c0000000-…10", "hours": 6.5}]}
 * }</pre>
 */
public record ReportPeopleRequest(@NotEmpty @Size(max = 50) List<@Valid ReportPersonRequest> people) {
}
