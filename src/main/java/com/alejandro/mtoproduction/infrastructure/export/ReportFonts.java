package com.alejandro.mtoproduction.infrastructure.export;

import com.lowagie.text.Font;
import com.lowagie.text.pdf.BaseFont;

import java.awt.Color;
import java.io.IOException;

/**
 * Las fuentes del PDF: Helvetica con la codificacion WinAnsi y <b>sin incrustar</b>. Es una de las catorce que trae todo
 * lector y cubre los acentos y la ñ sin llevar ningun .ttf en el jar. Lo que no cubre (un nombre en hebreo) se pierde al
 * imprimir; el .xlsx, que es Unicode, lo conserva.
 */
final class ReportFonts {

    private static final BaseFont HELVETICA = load(BaseFont.HELVETICA);
    private static final BaseFont HELVETICA_BOLD = load(BaseFont.HELVETICA_BOLD);

    /** El titulo de una tabla. */
    static final Font SECTION = new Font(HELVETICA_BOLD, 10f);
    static final Font TABLE_HEADER = new Font(HELVETICA_BOLD, 7f);
    static final Font CELL = new Font(HELVETICA, 7f);
    static final Font NOTE = new Font(HELVETICA, 8f, Font.ITALIC, Color.DARK_GRAY);

    static final BaseFont FOOTER_BASE = HELVETICA;
    static final float FOOTER_SIZE = 7.5f;

    private ReportFonts() {
    }

    /** La letra de lo que se dibuja, que se escribe sin pasar por un {@link Font}. */
    static BaseFont base(boolean bold) {
        return bold ? HELVETICA_BOLD : HELVETICA;
    }

    private static BaseFont load(String name) {
        try {
            return BaseFont.createFont(name, BaseFont.WINANSI, BaseFont.NOT_EMBEDDED);
        } catch (IOException exception) {
            // Las resuelve OpenPDF por nombre, sin tocar el disco: si falla, el jar esta roto.
            throw new IllegalStateException("The standard PDF font " + name + " could not be loaded", exception);
        }
    }
}
