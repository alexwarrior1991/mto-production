package com.alejandro.mtoproduction.application.dto.export;

/**
 * Un fichero ya generado, listo para la respuesta.
 *
 * <p>Va entero en memoria porque POI y OpenPDF construyen el documento antes de escribir el primer byte, y porque asi un
 * fallo a mitad todavia es el error JSON de siempre: escrito directamente en la respuesta, seria un fichero truncado bajo
 * un 200. El panel ocupa unas decenas de KB.</p>
 */
public record ExportedReport(String fileName, String contentType, byte[] content) {
}
