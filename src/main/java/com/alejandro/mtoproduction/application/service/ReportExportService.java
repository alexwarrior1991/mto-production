package com.alejandro.mtoproduction.application.service;

import com.alejandro.mtoproduction.application.dto.export.ExportedReport;
import com.alejandro.mtoproduction.application.dto.export.ReportFormat;
import com.alejandro.mtoproduction.application.dto.progress.ProductionDashboardResponse;

/**
 * Los informes como fichero. Recibe lo ya calculado, y no los filtros: asi se escribe fuera de la transaccion, sin tener una
 * conexion ocupada mientras se comprime un libro de Excel, y lo impreso es lo que se vio.
 */
public interface ReportExportService {

    /** @param format el de un fichero, no {@link ReportFormat#JSON} */
    ExportedReport exportDashboard(ProductionDashboardResponse dashboard, ReportFormat format);
}
