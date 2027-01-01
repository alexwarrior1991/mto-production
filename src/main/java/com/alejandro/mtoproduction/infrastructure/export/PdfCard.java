package com.alejandro.mtoproduction.infrastructure.export;

import com.alejandro.mtoproduction.application.dto.export.ReportTone;
import com.lowagie.text.Element;

import java.awt.Color;
import java.util.List;

/** La tarjeta en la que va cada grafica del PDF: su borde, su titulo y su leyenda. */
final class PdfCard {

    static final float PADDING = 10f;
    static final float LABEL_SIZE = 7f;
    static final float SMALL_SIZE = 6.5f;
    static final float SWATCH = 6f;
    /** Donde empieza lo dibujado, debajo del titulo y de la leyenda. */
    static final float BODY_TOP = 40f;

    private static final float CORNER = 5f;
    private static final float TITLE_BASELINE = 17f;
    private static final float TITLE_SIZE = 9f;
    private static final float LEGEND_TOP = TITLE_BASELINE + 7;
    private static final float TICK_WIDTH = 1.6f;

    private PdfCard() {
    }

    /** Como se pinta cada cosa en su grafica, para que la leyenda la enseñe igual. */
    enum Mark {
        FILL,
        LINE,
        TICK
    }

    record LegendEntry(String label, Mark mark, Color color) {

        static LegendEntry fill(String label, ReportTone tone) {
            return new LegendEntry(label, Mark.FILL, PdfCanvas.color(tone));
        }
    }

    static void frame(PdfCanvas canvas, float x, float width) {
        canvas.roundedRectangle(x + 0.5f, 0.5f, width - 1, canvas.height() - 1, CORNER, Color.WHITE, PdfCanvas.HAIRLINE);
    }

    static void draw(PdfCanvas canvas, String title) {
        frame(canvas, 0, canvas.width());
        canvas.text(PdfCanvas.fit(title, TITLE_SIZE, true, canvas.width() - 2 * PADDING), PADDING, TITLE_BASELINE, TITLE_SIZE, true,
                PdfCanvas.BRAND, Element.ALIGN_LEFT);
    }

    static void legend(PdfCanvas canvas, List<LegendEntry> entries) {
        float x = PADDING;
        for (LegendEntry entry : entries) {
            x = legendEntry(canvas, entry, x);
        }
    }

    private static float legendEntry(PdfCanvas canvas, LegendEntry entry, float x) {
        float width = entry.mark() == Mark.LINE ? 2 * SWATCH : SWATCH;
        switch (entry.mark()) {
            case FILL -> canvas.rectangle(x, LEGEND_TOP, SWATCH, SWATCH, entry.color());
            case LINE -> canvas.rectangle(x, LEGEND_TOP + SWATCH / 2 - 0.8f, width, 1.6f, entry.color());
            case TICK -> tick(canvas, x + SWATCH / 2, LEGEND_TOP - 1, SWATCH + 2);
        }
        canvas.text(entry.label(), x + width + 3, LEGEND_TOP + 6, SMALL_SIZE, false, PdfCanvas.MUTED, Element.ALIGN_LEFT);
        return x + width + 3 + PdfCanvas.widthOf(entry.label(), SMALL_SIZE, false) + 10;
    }

    /** La marca de lo previsto sobre una barra, con su borde blanco para que se vea tambien encima de lo hecho. */
    static void tick(PdfCanvas canvas, float x, float y, float height) {
        canvas.rectangle(x - TICK_WIDTH / 2 - 0.8f, y, TICK_WIDTH + 1.6f, height, Color.WHITE);
        canvas.rectangle(x - TICK_WIDTH / 2, y, TICK_WIDTH, height, PdfCanvas.INK);
    }

    static void empty(PdfCanvas canvas) {
        canvas.text("Nothing to show", canvas.width() / 2, canvas.height() / 2, LABEL_SIZE, false, PdfCanvas.MUTED, Element.ALIGN_CENTER);
    }
}
