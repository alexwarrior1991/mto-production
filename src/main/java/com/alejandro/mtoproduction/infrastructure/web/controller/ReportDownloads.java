package com.alejandro.mtoproduction.infrastructure.web.controller;

import com.alejandro.mtoproduction.application.dto.export.ExportedReport;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

/**
 * La respuesta con un informe ya exportado: lo unico que un controlador sabe de la exportacion, aparte del formato pedido.
 *
 * <p>El nombre es ASCII por construccion, asi que basta con {@code filename=}; y la cabecera se arma con
 * {@link ContentDisposition}, no concatenando. Fijar el {@code Content-Type} corta la negociacion: quien mande
 * {@code Accept: application/json} con {@code ?format=pdf} recibe el PDF que ha pedido, y por eso el mapeo no declara
 * {@code produces}.</p>
 */
final class ReportDownloads {

    /** Lo que OpenAPI cuenta del parametro. */
    static final String FORMAT = "json (the default), xlsx or pdf. The file is served as an attachment "
            + "with a stable, sortable name.";

    private ReportDownloads() {
    }

    static ResponseEntity<byte[]> of(ExportedReport report) {
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(report.contentType()))
                .contentLength(report.content().length)
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename(report.fileName()).build().toString())
                .body(report.content());
    }
}
