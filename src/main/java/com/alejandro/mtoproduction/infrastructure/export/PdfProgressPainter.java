package com.alejandro.mtoproduction.infrastructure.export;

import com.alejandro.mtoproduction.application.dto.export.ReportFigure.CurvePoint;
import com.alejandro.mtoproduction.application.dto.export.ReportFigure.ProgressBar;
import com.alejandro.mtoproduction.application.dto.export.ReportFigure.ProgressBars;
import com.alejandro.mtoproduction.application.dto.export.ReportFigure.ProgressCurve;
import com.alejandro.mtoproduction.application.dto.export.ReportTone;
import com.alejandro.mtoproduction.infrastructure.export.PdfCard.LegendEntry;
import com.alejandro.mtoproduction.infrastructure.export.PdfCard.Mark;
import com.lowagie.text.Element;

import java.awt.Color;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Function;

/** El avance en el PDF: las barras de 0 a 100 % con la marca de lo previsto, y la curva de lo real y lo previsto. */
final class PdfProgressPainter {

    private static final Color DONE = PdfCanvas.color(ReportTone.DONE);
    private static final Color PLANNED = PdfCanvas.color(ReportTone.UNPLANNED);
    private static final Color TRACK = new Color(0xE3, 0xEA, 0xE6);
    private static final DateTimeFormatter MONTH = DateTimeFormatter.ofPattern("MMM yy", Locale.ENGLISH);
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("d MMM yy", Locale.ENGLISH);
    /** Lo que ocupa el rotulo de un mes, para no escribir uno encima de otro. */
    private static final float MONTH_WIDTH = 28f;
    private static final float[] DASHES = {3f, 2f};

    private PdfProgressPainter() {
    }

    // -------------------------------------------------------------------------------------- barras

    static void paint(PdfCanvas canvas, ProgressBars figure) {
        PdfCard.draw(canvas, figure.title());
        if (figure.rows().isEmpty()) {
            PdfCard.empty(canvas);
            return;
        }
        PdfCard.legend(canvas, barsLegend(figure));
        float labels = Math.min(canvas.width() * 0.4f, (float) figure.rows().stream()
                .mapToDouble(row -> PdfCanvas.widthOf(row.name(), PdfCard.LABEL_SIZE, false)).max().orElse(0)) + 6;
        float left = PdfCard.PADDING + labels;
        float right = canvas.width() - PdfCard.PADDING;
        float length = right - PdfCanvas.widthOf("100%", PdfCard.LABEL_SIZE, true) - 6 - left;
        float step = (canvas.height() - PdfCard.BODY_TOP - PdfCard.PADDING) / figure.rows().size();
        float thickness = Math.min(11f, step * 0.6f);
        for (int index = 0; index < figure.rows().size(); index++) {
            ProgressBar row = figure.rows().get(index);
            float y = PdfCard.BODY_TOP + step * index + (step - thickness) / 2;
            float baseline = y + thickness / 2 + PdfCard.LABEL_SIZE * 0.35f;
            canvas.text(PdfCanvas.fit(row.name(), PdfCard.LABEL_SIZE, false, labels - 6), left - 6, baseline, PdfCard.LABEL_SIZE, false,
                    PdfCanvas.INK, Element.ALIGN_RIGHT);
            canvas.rectangle(left, y, length, thickness, TRACK);
            canvas.rectangle(left, y, length * fraction(row.done()), thickness, DONE);
            if (row.planned() != null) {
                PdfCard.tick(canvas, left + length * fraction(row.planned()), y - 2, thickness + 4);
            }
            canvas.text(percent(row.done()), right, baseline, PdfCard.LABEL_SIZE, true, PdfCanvas.INK, Element.ALIGN_RIGHT);
        }
    }

    private static List<LegendEntry> barsLegend(ProgressBars figure) {
        List<LegendEntry> legend = new ArrayList<>(List.of(LegendEntry.fill("Done", ReportTone.DONE), new LegendEntry("Pending", Mark.FILL, TRACK)));
        if (figure.anyPlanned()) {
            legend.add(new LegendEntry("Planned by now", Mark.TICK, PdfCanvas.INK));
        }
        return legend;
    }

    // --------------------------------------------------------------------------------------- curva

    static void paint(PdfCanvas canvas, ProgressCurve figure) {
        PdfCard.draw(canvas, figure.title());
        List<LegendEntry> legend = new ArrayList<>(List.of(new LegendEntry("Actual", Mark.LINE, DONE)));
        if (figure.anyPlanned()) {
            legend.add(new LegendEntry("Planned", Mark.LINE, PLANNED));
        }
        PdfCard.legend(canvas, legend);
        new Plot(canvas, figure).draw();
    }

    /** El recuadro de la curva: los dias, a lo ancho, a escala; de 0 a 100 %, a lo alto. */
    private static final class Plot {

        private static final int GRID_LINES = 4;

        private final PdfCanvas canvas;
        private final ProgressCurve figure;
        private final LocalDate first;
        private final long days;
        private final float left = PdfCard.PADDING + 24;
        private final float right;
        private final float top = PdfCard.BODY_TOP + 4;
        private final float bottom;

        private Plot(PdfCanvas canvas, ProgressCurve figure) {
            this.canvas = canvas;
            this.figure = figure;
            this.first = figure.points().getFirst().date();
            this.days = Math.max(1, ChronoUnit.DAYS.between(first, figure.points().getLast().date()));
            this.right = canvas.width() - PdfCard.PADDING - 6;
            this.bottom = canvas.height() - 22;
        }

        private float x(LocalDate day) {
            return left + (right - left) * ChronoUnit.DAYS.between(first, day) / days;
        }

        private float y(BigDecimal ratio) {
            return bottom - (bottom - top) * fraction(ratio);
        }

        private void draw() {
            grid();
            months();
            line(CurvePoint::planned, PLANNED, 1.2f, DASHES);
            line(CurvePoint::done, DONE, 2f, null);
            now();
        }

        private void grid() {
            for (int index = 0; index <= GRID_LINES; index++) {
                float y = bottom - (bottom - top) * index / GRID_LINES;
                canvas.line(left, y, right, y, 0.5f, PdfCanvas.HAIRLINE);
                canvas.text(100 * index / GRID_LINES + "%", left - 4, y + 2.4f, PdfCard.SMALL_SIZE, false, PdfCanvas.MUTED, Element.ALIGN_RIGHT);
            }
        }

        /** Los meses en su sitio, los que caben sin pisarse. */
        private void months() {
            float free = left;
            LocalDate last = figure.points().getLast().date();
            for (YearMonth month = YearMonth.from(first.plusDays(1)); !month.atDay(1).isAfter(last); month = month.plusMonths(1)) {
                LocalDate day = month.atDay(1).isBefore(first) ? first : month.atDay(1);
                float x = x(day);
                if (x >= free && x + MONTH_WIDTH <= right + PdfCard.PADDING) {
                    canvas.text(MONTH.format(month), x, canvas.height() - 10, PdfCard.SMALL_SIZE, false, PdfCanvas.MUTED, Element.ALIGN_LEFT);
                    free = x + MONTH_WIDTH;
                }
            }
        }

        private void line(Function<CurvePoint, BigDecimal> value, Color color, float thickness, float[] dashes) {
            List<CurvePoint> known = figure.points().stream().filter(point -> value.apply(point) != null).toList();
            float[] points = new float[2 * known.size()];
            for (int index = 0; index < known.size(); index++) {
                points[2 * index] = x(known.get(index).date());
                points[2 * index + 1] = y(value.apply(known.get(index)));
            }
            canvas.polyline(points, color, thickness, dashes);
        }

        /**
         * El ultimo dia que se sabe, con lo que lleva y lo que deberia llevar. Las curvas suben: encima y a la izquierda de la
         * mas alta no hay nada, y debajo y a la derecha de la mas baja tampoco, y ahi se escribe cada una.
         */
        private void now() {
            figure.points().stream().filter(point -> point.date().equals(figure.asOf())).findFirst().ifPresent(point -> {
                float x = x(point.date());
                canvas.line(x, top, x, bottom, 0.6f, PdfCanvas.BRAND);
                label(DAY.format(point.date()), x, bottom - 4, true, false, PdfCanvas.BRAND);
                boolean ahead = point.done() != null && point.planned() != null && point.done().compareTo(point.planned()) > 0;
                mark("Planned ", point.planned(), PLANNED, x, ahead);
                mark("Actual ", point.done(), DONE, x, !ahead && point.planned() != null);
            });
        }

        private void mark(String name, BigDecimal ratio, Color color, float x, boolean below) {
            if (ratio != null) {
                label(name + percent(ratio), x, y(ratio) + (below ? 9 : -4), below, true, PdfCanvas.INK);
                canvas.circle(x, y(ratio), 2.6f, color, Color.WHITE, 0.8f);
            }
        }

        /** A un lado de la raya o, si ahi no cabe, al otro; con su fondo, por si entonces cae encima de una curva. */
        private void label(String text, float x, float baseline, boolean toTheRight, boolean bold, Color color) {
            float size = bold ? PdfCard.LABEL_SIZE : PdfCard.SMALL_SIZE;
            float width = PdfCanvas.widthOf(text, size, bold);
            boolean right = toTheRight ? x + 5 + width <= this.right : x - 5 - width < left;
            float start = right ? x + 5 : x - 5 - width;
            canvas.rectangle(start - 1, baseline - size + 1, width + 2, size + 0.5f, Color.WHITE);
            canvas.text(text, start, baseline, size, bold, color, Element.ALIGN_LEFT);
        }
    }

    // --------------------------------------------------------------------------------------- comun

    private static float fraction(BigDecimal ratio) {
        return ratio == null ? 0 : Math.clamp(ratio.floatValue(), 0f, 1f);
    }

    private static String percent(BigDecimal ratio) {
        return ratio == null ? "-" : ratio.movePointRight(2).setScale(0, RoundingMode.HALF_UP) + "%";
    }
}
