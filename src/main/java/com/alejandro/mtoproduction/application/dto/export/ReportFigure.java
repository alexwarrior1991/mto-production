package com.alejandro.mtoproduction.application.dto.export;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Algo que un informe enseña dibujado, sin saber con que se dibuja: el PDF traza vectores y el .xlsx pone graficas de
 * Excel sobre sus datos. Sellada por lo mismo que {@link ReportValue}.
 */
public sealed interface ReportFigure {

    String title();

    /** Cifras sueltas, cada una con su etiqueta y lo que la explica. */
    record Tiles(String title, List<Tile> tiles) implements ReportFigure {

        public Tiles {
            tiles = List.copyOf(tiles);
        }
    }

    record Tile(String label, String value, String note) {
    }

    /**
     * El reparto de un total.
     *
     * @param center  lo que va en el hueco
     * @param caption lo que dice que es
     */
    record Donut(String title, String center, String caption, List<Slice> slices) implements ReportFigure {

        public Donut {
            slices = List.copyOf(slices);
        }

        public long total() {
            return slices.stream().mapToLong(Slice::value).sum();
        }
    }

    record Slice(String label, long value, ReportTone tone) {
    }

    /**
     * El avance de varias cosas, de 0 a 100 %, con la marca de lo que deberian llevar.
     *
     * @param rows el avance y lo previsto, de 0 a 1; lo previsto, nulo si no tiene
     */
    record ProgressBars(String title, List<ProgressBar> rows) implements ReportFigure {

        public ProgressBars {
            rows = List.copyOf(rows);
        }

        public boolean anyPlanned() {
            return rows.stream().anyMatch(row -> row.planned() != null);
        }
    }

    record ProgressBar(String name, BigDecimal done, BigDecimal planned) {
    }

    /**
     * Lo real y lo previsto a lo largo del tiempo, de 0 a 1.
     *
     * @param asOf el dia hasta el que se sabe lo real
     */
    record ProgressCurve(String title, List<CurvePoint> points, LocalDate asOf) implements ReportFigure {

        public ProgressCurve {
            points = List.copyOf(points);
        }

        public boolean anyPlanned() {
            return points.stream().anyMatch(point -> point.planned() != null);
        }
    }

    /** @param done nulo cuando todavia no ha pasado */
    record CurvePoint(LocalDate date, BigDecimal done, BigDecimal planned) {
    }

    /**
     * Barras: una serie por cosa que se cuenta y un valor por categoria en cada una.
     *
     * @param notes lo que se escribe al final de cada barra horizontal; vacia, cuanto suma
     */
    record Bars(String title, Orientation orientation, boolean stacked, List<String> categories, List<Series> series, List<String> notes)
            implements ReportFigure {

        public Bars {
            categories = List.copyOf(categories);
            series = List.copyOf(series);
            notes = List.copyOf(notes);
            int expected = categories.size();
            if (series.stream().anyMatch(one -> one.values().size() != expected)) {
                throw new IllegalArgumentException("Every series of '" + title + "' needs one value per category: " + expected);
            }
            if (!notes.isEmpty() && notes.size() != expected) {
                throw new IllegalArgumentException("'" + title + "' needs one note per category or none: " + expected);
            }
        }
    }

    enum Orientation {
        /** Una fila por categoria: nombres largos, muchas categorias. */
        HORIZONTAL,
        /** Una columna por categoria: el tiempo. */
        VERTICAL
    }

    /** Las cifras van redondeadas, que es como se leen en una grafica; las exactas, en las tablas. */
    record Series(String name, ReportTone tone, List<Long> values) {

        public Series {
            values = List.copyOf(values);
        }
    }
}
