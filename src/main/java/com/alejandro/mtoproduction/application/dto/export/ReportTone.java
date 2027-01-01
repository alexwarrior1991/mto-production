package com.alejandro.mtoproduction.application.dto.export;

/**
 * Lo que significa un color en un informe. Son los del panel de las aplicaciones ({@code dashboardColors.js} de
 * mto-frontend y {@code DashboardColors} de mto-backoffice), para que el papel y la pantalla se lean igual: un cambio
 * aqui se lleva alli.
 */
public enum ReportTone {

    DONE(0x17804A),
    PLANNED(0x9AAAA1),

    AHEAD(0x80CF9E),
    ON_TRACK(0x3B82C4),
    BEHIND(0xE2510F),
    NOT_DUE(0xC5CFC9),
    UNPLANNED(0x7B8A82),

    DRAFT(0xC5CFC9),
    SUBMITTED(0xE8A400),
    APPROVED(0x17804A);

    private final int rgb;

    ReportTone(int rgb) {
        this.rgb = rgb;
    }

    public int rgb() {
        return rgb;
    }
}
