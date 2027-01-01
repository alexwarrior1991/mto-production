package com.alejandro.mtoproduction.application.service;

import com.alejandro.mtoproduction.application.dto.progress.ProductionDashboardResponse;

import java.time.LocalDate;

/** El panel de produccion. Como el avance, no se guarda: se calcula al pedirlo. */
public interface ProductionDashboardService {

    /**
     * De la obra entera, de un paquete o de una via.
     *
     * @param from sin el, el primer dia de la obra: el del primer parte o el del primer objetivo
     * @param to   sin el, el ultimo: el del ultimo objetivo, u hoy si ya paso
     */
    ProductionDashboardResponse dashboard(Long executionPackageId, Long trackId, LocalDate from, LocalDate to);
}
