package com.alejandro.mtoproduction.application.dto.export;

import com.alejandro.mtoproduction.application.exception.ValidationException;

import java.util.Arrays;

/**
 * El formato en el que se pide un informe: el parametro {@code ?format}. {@link #JSON} no es un fichero y no tiene
 * exportador, pero es un valor valido y el de por defecto.
 */
public enum ReportFormat {

    JSON,
    XLSX,
    PDF;

    /**
     * Sin distinguir mayusculas; en blanco, JSON. Uno desconocido es un 400 {@code VAL-001} que dice cuales hay: declarado
     * como enumerado en el controlador, {@code format=xlsx} fallaria y {@code format=XLSX} no.
     */
    public static ReportFormat of(String value) {
        if (value == null || value.isBlank()) {
            return JSON;
        }
        String requested = value.trim();
        return Arrays.stream(values()).filter(format -> format.name().equalsIgnoreCase(requested)).findFirst()
                .orElseThrow(() -> new ValidationException(
                        "Unknown report format '%s'. Supported formats: json (default), xlsx, pdf.".formatted(requested)));
    }

    public boolean isJson() {
        return this == JSON;
    }
}
