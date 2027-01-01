package com.alejandro.mtoproduction.configuration.reports;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.DateTimeException;
import java.time.ZoneId;

/**
 * Los informes ({@code app.reports.*}).
 *
 * @param timeZone la zona en la que se dice cuando se genero uno: un identificador IANA, {@code Asia/Jerusalem} por defecto,
 *                 donde trabajan los equipos. Mal escrita, la aplicacion no arranca.
 */
@ConfigurationProperties(prefix = "app.reports")
public record ReportProperties(String timeZone) {

    public static final String DEFAULT_TIME_ZONE = "Asia/Jerusalem";

    public ReportProperties {
        timeZone = timeZone == null || timeZone.isBlank() ? DEFAULT_TIME_ZONE : timeZone.trim();
        try {
            ZoneId.of(timeZone);
        } catch (DateTimeException invalid) {
            throw new IllegalArgumentException("app.reports.time-zone '" + timeZone
                    + "' is not a time zone: use an IANA id such as Asia/Jerusalem or Europe/Madrid", invalid);
        }
    }

    public ZoneId zone() {
        return ZoneId.of(timeZone);
    }
}
