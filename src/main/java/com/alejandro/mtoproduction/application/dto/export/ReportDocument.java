package com.alejandro.mtoproduction.application.dto.export;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Un informe listo para escribir, sin saber todavia en que formato: es lo unico que ven los exportadores, y por eso cada
 * uno es una clase que no sabe de produccion. Van antes las figuras, por filas, y detras las tablas.
 *
 * <p>{@code generatedAt} llega ya en la zona del informe: los exportadores escriben fechas, no las situan.</p>
 *
 * @param fileBaseName el nombre del fichero, sin extension
 * @param sheetName    el de la primera hoja del .xlsx
 */
public record ReportDocument(
        String fileBaseName,
        String sheetName,
        String title,
        String subtitle,
        LocalDateTime generatedAt,
        List<FigureRow> figures,
        List<Appendix> appendices
) {

    public ReportDocument {
        figures = List.copyOf(figures);
        appendices = List.copyOf(appendices);
    }

    /** Las figuras que van una al lado de otra. */
    public record FigureRow(List<FigureSlot> slots) {

        public FigureRow {
            slots = List.copyOf(slots);
        }

        public static FigureRow of(FigureSlot... slots) {
            return new FigureRow(List.of(slots));
        }
    }

    /** @param weight el ancho de la figura respecto a las de su fila */
    public record FigureSlot(ReportFigure figure, int weight) {
    }

    /**
     * Una tabla con su titulo, que tambien es el nombre de su hoja en el .xlsx. Puede no tener filas, y entonces lo dice: es
     * mejor que dejar al lector preguntandose si la seccion se perdio.
     *
     * @param printed falso si solo va al .xlsx: lo que en papel ya dicen las graficas con sus cifras
     */
    public record Appendix(String title, Table table, boolean printed) {
    }

    public record Table(List<Column> columns, List<List<ReportValue>> rows) {

        /** Una fila con mas o menos valores que columnas no se puede escribir bien: falla aqui, donde se ve quien la hizo. */
        public Table {
            columns = List.copyOf(columns);
            rows = rows.stream().map(List::copyOf).toList();
            for (int index = 0; index < rows.size(); index++) {
                if (rows.get(index).size() != columns.size()) {
                    throw new IllegalArgumentException("Report row %d has %d values but the table declares %d columns"
                            .formatted(index, rows.get(index).size(), columns.size()));
                }
            }
        }
    }

    /** @param printWeight ancho relativo al imprimir; con 0 la columna no se imprime: en una hoja sobra ancho, y en un A4 no */
    public record Column(String header, int printWeight) {

        public boolean printed() {
            return printWeight > 0;
        }
    }
}
