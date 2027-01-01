package com.alejandro.mtoproduction.infrastructure.export;

import com.alejandro.mtoproduction.application.dto.export.ReportFigure.Bars;
import com.alejandro.mtoproduction.application.dto.export.ReportFigure.Donut;
import com.alejandro.mtoproduction.application.dto.export.ReportFigure.Orientation;
import com.alejandro.mtoproduction.application.dto.export.ReportFigure.Series;
import com.alejandro.mtoproduction.application.dto.export.ReportFigure.Slice;
import com.alejandro.mtoproduction.application.dto.export.ReportFigure.Tile;
import com.alejandro.mtoproduction.application.dto.export.ReportFigure.Tiles;
import com.alejandro.mtoproduction.infrastructure.export.PdfCard.LegendEntry;
import com.lowagie.text.Element;

import java.awt.Color;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.IntStream;

/** Las graficas de recuentos del PDF: cifras, anillos y barras. Cada una llena el lienzo que se le da. */
final class PdfChartPainter {

    private PdfChartPainter() {
    }

    // -------------------------------------------------------------------------------------- cifras

    static void paint(PdfCanvas canvas, Tiles figure) {
        float gap = 8f;
        int count = figure.tiles().size();
        float tileWidth = (canvas.width() - gap * (count - 1)) / count;
        for (int index = 0; index < count; index++) {
            tile(canvas, figure.tiles().get(index), index * (tileWidth + gap), tileWidth);
        }
    }

    private static void tile(PdfCanvas canvas, Tile tile, float x, float width) {
        PdfCard.frame(canvas, x, width);
        float available = width - 2 * PdfCard.PADDING;
        canvas.text(PdfCanvas.fit(tile.label(), PdfCard.LABEL_SIZE, false, available), x + PdfCard.PADDING, 15, PdfCard.LABEL_SIZE, false, PdfCanvas.MUTED, Element.ALIGN_LEFT);
        canvas.text(PdfCanvas.fit(tile.value(), 17, true, available), x + PdfCard.PADDING, 35, 17, true, PdfCanvas.BRAND, Element.ALIGN_LEFT);
        canvas.text(PdfCanvas.fit(tile.note(), PdfCard.LABEL_SIZE, false, available), x + PdfCard.PADDING, 48, PdfCard.LABEL_SIZE, false, PdfCanvas.MUTED, Element.ALIGN_LEFT);
    }

    // -------------------------------------------------------------------------------------- anillo

    static void paint(PdfCanvas canvas, Donut figure) {
        PdfCard.draw(canvas, figure.title());
        float radius = Math.min((canvas.height() - PdfCard.BODY_TOP) / 2 - PdfCard.PADDING, canvas.width() * 0.22f);
        float centerX = PdfCard.PADDING + radius + 2;
        float centerY = PdfCard.BODY_TOP - 8 + (canvas.height() - PdfCard.BODY_TOP) / 2;
        ring(canvas, figure, centerX, centerY, radius);
        canvas.text(figure.center(), centerX, centerY + 3, 13, true, PdfCanvas.INK, Element.ALIGN_CENTER);
        canvas.text(figure.caption(), centerX, centerY + 12, 6.5f, false, PdfCanvas.MUTED, Element.ALIGN_CENTER);
        shares(canvas, figure, centerX + radius + 12, centerY);
    }

    private static void ring(PdfCanvas canvas, Donut figure, float centerX, float centerY, float radius) {
        long total = figure.total();
        if (total == 0) {
            segment(canvas, centerX, centerY, radius, 0, 1, PdfCanvas.HAIRLINE);
            return;
        }
        double from = 0;
        for (Slice slice : figure.slices()) {
            double to = from + (double) slice.value() / total;
            if (slice.value() > 0) {
                segment(canvas, centerX, centerY, radius, from, to, PdfCanvas.color(slice.tone()));
            }
            from = to;
        }
    }

    /** Un trozo del anillo, de una fraccion de la vuelta a otra, desde arriba y en el sentido de las agujas del reloj. */
    private static void segment(PdfCanvas canvas, float centerX, float centerY, float radius, double from, double to, Color color) {
        int steps = Math.max(2, (int) Math.ceil((to - from) * 90));
        float inner = radius * 0.62f;
        float[] points = new float[4 * (steps + 1)];
        for (int step = 0; step <= steps; step++) {
            double angle = 2 * Math.PI * (from + (to - from) * step / steps);
            float sin = (float) Math.sin(angle);
            float cos = (float) Math.cos(angle);
            points[2 * step] = centerX + radius * sin;
            points[2 * step + 1] = centerY - radius * cos;
            points[points.length - 2 * step - 2] = centerX + inner * sin;
            points[points.length - 2 * step - 1] = centerY - inner * cos;
        }
        // El borde blanco es el hueco entre trozos.
        canvas.polygon(points, color, Color.WHITE, 1.4f);
    }

    private static void shares(PdfCanvas canvas, Donut figure, float x, float centerY) {
        float step = 17f;
        float y = centerY - step * (figure.slices().size() - 1) / 2f;
        float right = canvas.width() - PdfCard.PADDING;
        for (Slice slice : figure.slices()) {
            canvas.rectangle(x, y - PdfCard.SWATCH + 1, PdfCard.SWATCH, PdfCard.SWATCH, PdfCanvas.color(slice.tone()));
            String value = slice.value() + " · " + percent(slice.value(), figure.total());
            canvas.text(value, right, y, PdfCard.LABEL_SIZE, true, PdfCanvas.INK, Element.ALIGN_RIGHT);
            canvas.text(PdfCanvas.fit(slice.label(), PdfCard.LABEL_SIZE, false, right - PdfCanvas.widthOf(value, PdfCard.LABEL_SIZE, true) - x - PdfCard.SWATCH - 8),
                    x + PdfCard.SWATCH + 4, y, PdfCard.LABEL_SIZE, false, PdfCanvas.INK, Element.ALIGN_LEFT);
            y += step;
        }
    }

    static String percent(long part, long total) {
        return total == 0 ? "0%" : BigDecimal.valueOf(100 * part).divide(BigDecimal.valueOf(total), 0, RoundingMode.HALF_UP) + "%";
    }

    // -------------------------------------------------------------------------------------- barras

    static void paint(PdfCanvas canvas, Bars figure) {
        PdfCard.draw(canvas, figure.title());
        if (figure.series().size() > 1) {
            // Con una sola, el titulo ya dice que es.
            PdfCard.legend(canvas, figure.series().stream().map(series -> LegendEntry.fill(series.name(), series.tone())).toList());
        }
        if (figure.categories().isEmpty()) {
            PdfCard.empty(canvas);
        } else if (figure.orientation() == Orientation.HORIZONTAL) {
            horizontal(canvas, figure);
        } else {
            vertical(canvas, figure);
        }
    }

    private static void horizontal(PdfCanvas canvas, Bars figure) {
        List<String> names = figure.categories();
        float labels = Math.min(canvas.width() * 0.36f,
                (float) names.stream().mapToDouble(name -> PdfCanvas.widthOf(name, PdfCard.LABEL_SIZE, false)).max().orElse(0)) + 6;
        List<String> notes = notesOf(figure);
        float notesWidth = (float) notes.stream().mapToDouble(note -> PdfCanvas.widthOf(note, PdfCard.LABEL_SIZE, true)).max().orElse(0) + 6;
        float left = PdfCard.PADDING + labels;
        float available = canvas.width() - PdfCard.PADDING - notesWidth - left;
        float step = (canvas.height() - PdfCard.BODY_TOP - PdfCard.PADDING) / names.size();
        float thickness = Math.min(13f, step * 0.68f);
        long longest = Math.max(1, longest(figure));
        for (int category = 0; category < names.size(); category++) {
            float y = PdfCard.BODY_TOP + step * category + (step - thickness) / 2;
            float baseline = y + thickness / 2 + PdfCard.LABEL_SIZE * 0.35f;
            canvas.text(PdfCanvas.fit(names.get(category), PdfCard.LABEL_SIZE, false, labels - 6), left - 6, baseline, PdfCard.LABEL_SIZE, false, PdfCanvas.INK, Element.ALIGN_RIGHT);
            float x = left;
            for (Series series : figure.series()) {
                float length = available * series.values().get(category) / longest;
                canvas.rectangle(x, y, Math.max(0, length - 0.8f), thickness, PdfCanvas.color(series.tone()));
                x += length;
            }
            canvas.text(notes.get(category), canvas.width() - PdfCard.PADDING, baseline, PdfCard.LABEL_SIZE, true, PdfCanvas.INK, Element.ALIGN_RIGHT);
        }
    }

    /** Lo que se escribe al final de cada barra: lo que diga la figura o, si no dice nada, cuanto suma. */
    private static List<String> notesOf(Bars figure) {
        return figure.notes().isEmpty()
                ? IntStream.range(0, figure.categories().size()).mapToObj(category -> String.valueOf(sum(figure, category))).toList()
                : figure.notes();
    }

    private static void vertical(PdfCanvas canvas, Bars figure) {
        float bottom = canvas.height() - 22;
        float left = PdfCard.PADDING + 18;
        float right = canvas.width() - PdfCard.PADDING;
        float plot = bottom - PdfCard.BODY_TOP - 6;
        long top = niceTop(longest(figure));
        for (int tick = 0; tick <= 4; tick++) {
            if (top * tick % 4 != 0) {
                continue;
            }
            float y = bottom - plot * tick / 4;
            canvas.line(left, y, right, y, 0.5f, PdfCanvas.HAIRLINE);
            canvas.text(String.valueOf(top * tick / 4), left - 4, y + 2.4f, 6.5f, false, PdfCanvas.MUTED, Element.ALIGN_RIGHT);
        }
        int categories = figure.categories().size();
        float step = (right - left) / categories;
        int bars = figure.stacked() ? 1 : figure.series().size();
        float thickness = Math.min(16f, step * 0.72f / bars);
        int every = Math.max(1, (int) Math.ceil(categories * 26f / (right - left)));
        for (int category = 0; category < categories; category++) {
            float center = left + step * (category + 0.5f);
            column(canvas, figure, category, center - thickness * bars / 2, thickness, bottom, plot / top);
            if (category % every == 0) {
                canvas.text(figure.categories().get(category), center, canvas.height() - 10, 6.5f, false, PdfCanvas.MUTED, Element.ALIGN_CENTER);
            }
        }
    }

    private static void column(PdfCanvas canvas, Bars figure, int category, float left, float thickness, float bottom, float unit) {
        float x = left;
        float y = bottom;
        for (Series series : figure.series()) {
            long value = series.values().get(category);
            float length = value * unit;
            canvas.rectangle(x + 0.5f, y - length, thickness - 1, length, PdfCanvas.color(series.tone()));
            if (value > 0 && thickness >= 9) {
                boolean inside = figure.stacked();
                if (!inside || length > 9) {
                    canvas.text(String.valueOf(value), x + thickness / 2, inside ? y - length / 2 + 2 : y - length - 2, 6f, true,
                            inside ? Color.WHITE : PdfCanvas.INK, Element.ALIGN_CENTER);
                }
            }
            if (figure.stacked()) {
                y -= length;
            } else {
                x += thickness;
            }
        }
    }

    // --------------------------------------------------------------------------------------- comun

    private static long longest(Bars figure) {
        List<Long> lengths = new ArrayList<>();
        for (int category = 0; category < figure.categories().size(); category++) {
            int index = category;
            lengths.add(figure.stacked() ? sum(figure, category)
                    : figure.series().stream().mapToLong(series -> series.values().get(index)).max().orElse(0));
        }
        return lengths.stream().mapToLong(Long::longValue).max().orElse(0);
    }

    private static long sum(Bars figure, int category) {
        return figure.series().stream().mapToLong(series -> series.values().get(category)).sum();
    }

    /** El tope del eje: el primero de 4, 8, 12, 20, 40, 80... que cubre el valor mas alto, para que las cuatro rayas sean enteras. */
    private static long niceTop(long highest) {
        long unit = 4;
        while (true) {
            for (long factor : new long[] {1, 2, 3, 5}) {
                if (unit * factor >= highest) {
                    return unit * factor;
                }
            }
            unit *= 10;
        }
    }
}
