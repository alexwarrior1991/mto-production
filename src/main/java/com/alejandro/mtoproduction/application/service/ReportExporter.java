package com.alejandro.mtoproduction.application.service;

import com.alejandro.mtoproduction.application.dto.export.ExportedReport;
import com.alejandro.mtoproduction.application.dto.export.ReportDocument;
import com.alejandro.mtoproduction.application.dto.export.ReportFormat;

/**
 * Escribe un {@link ReportDocument} en un formato. Las implementaciones viven en {@code infrastructure/export}, que es el
 * unico sitio que conoce POI y OpenPDF, y se registran solas por estar en el contexto: un formato nuevo es un
 * {@code @Component} y su constante en {@link ReportFormat}.
 *
 * <p>Son <b>sin estado</b>: un solo bean por formato para todas las peticiones. Los estilos de un libro y los eventos de
 * pagina de un PDF nacen y mueren dentro de {@link #export(ReportDocument)}.</p>
 */
public interface ReportExporter {

    /** Nunca {@link ReportFormat#JSON}: eso es la respuesta de siempre, no un fichero. */
    ReportFormat format();

    ExportedReport export(ReportDocument document);
}
