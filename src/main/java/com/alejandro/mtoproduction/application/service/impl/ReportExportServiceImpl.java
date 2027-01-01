package com.alejandro.mtoproduction.application.service.impl;

import com.alejandro.mtoproduction.application.dto.export.ExportedReport;
import com.alejandro.mtoproduction.application.dto.export.ReportDocument;
import com.alejandro.mtoproduction.application.dto.export.ReportFormat;
import com.alejandro.mtoproduction.application.dto.progress.ProductionDashboardResponse;
import com.alejandro.mtoproduction.application.service.ReportExportService;
import com.alejandro.mtoproduction.application.service.ReportExporter;
import com.alejandro.mtoproduction.configuration.reports.ReportProperties;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Compone el documento de un informe y se lo da al exportador de su formato. Los exportadores se indexan al arrancar, como
 * los manejadores de eventos: uno repetido, o un formato declarado que nadie escribe, no dejan arrancar, en vez de ser un
 * 500 la primera vez que alguien lo pida.
 */
@Service
class ReportExportServiceImpl implements ReportExportService {

    private final Map<ReportFormat, ReportExporter> exporters;
    private final ReportProperties properties;

    ReportExportServiceImpl(List<ReportExporter> exporters, ReportProperties properties) {
        this.exporters = indexByFormat(exporters);
        this.properties = properties;
    }

    @Override
    public ExportedReport exportDashboard(ProductionDashboardResponse dashboard, ReportFormat format) {
        return write(DashboardReportLayout.of(dashboard, LocalDateTime.ofInstant(dashboard.generatedAt(), properties.zone())), format);
    }

    private ExportedReport write(ReportDocument document, ReportFormat format) {
        ReportExporter exporter = exporters.get(format);
        if (exporter == null) {
            throw new IllegalArgumentException(format + " is not a file format: the caller answers the response itself");
        }
        return exporter.export(document);
    }

    private static Map<ReportFormat, ReportExporter> indexByFormat(List<ReportExporter> exporters) {
        Map<ReportFormat, ReportExporter> index = new EnumMap<>(ReportFormat.class);
        for (ReportExporter exporter : exporters) {
            ReportExporter previous = index.put(exporter.format(), exporter);
            if (previous != null) {
                throw new IllegalStateException("Two exporters claim the report format %s: %s and %s"
                        .formatted(exporter.format(), previous.getClass().getName(), exporter.getClass().getName()));
            }
        }
        Arrays.stream(ReportFormat.values()).filter(format -> format.isJson() == index.containsKey(format)).findFirst().ifPresent(format -> {
            throw new IllegalStateException(format.isJson() ? "JSON is not a file: no exporter writes it" : "No exporter writes the report format " + format);
        });
        return index;
    }
}
