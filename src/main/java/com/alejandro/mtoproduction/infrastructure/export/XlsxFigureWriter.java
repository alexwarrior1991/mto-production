package com.alejandro.mtoproduction.infrastructure.export;

import com.alejandro.mtoproduction.application.dto.export.ReportDocument.FigureRow;
import com.alejandro.mtoproduction.application.dto.export.ReportDocument.FigureSlot;
import com.alejandro.mtoproduction.application.dto.export.ReportFigure;
import com.alejandro.mtoproduction.application.dto.export.ReportFigure.Bars;
import com.alejandro.mtoproduction.application.dto.export.ReportFigure.Donut;
import com.alejandro.mtoproduction.application.dto.export.ReportFigure.ProgressBars;
import com.alejandro.mtoproduction.application.dto.export.ReportFigure.ProgressCurve;
import com.alejandro.mtoproduction.application.dto.export.ReportFigure.Tile;
import com.alejandro.mtoproduction.application.dto.export.ReportFigure.Tiles;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.util.CellRangeAddress;
import org.apache.poi.xssf.usermodel.XSSFClientAnchor;
import org.apache.poi.xssf.usermodel.XSSFSheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

import java.util.List;
import java.util.stream.IntStream;

/**
 * Pone las figuras de un informe en el libro: las cifras y las graficas, en la primera hoja, y los datos de cada grafica, en
 * la suya, para que sigan siendo de Excel y se puedan tocar.
 */
final class XlsxFigureWriter {

    /** Divisible entre las figuras que van juntas: seis cifras, o tres graficas de 5, 3 y 3 partes. */
    private static final int GRID_COLUMNS = 24;
    private static final int GRID_CHARS = 8;
    private static final int CHART_ROWS = 16;
    private static final int TILE_ROWS = 3;
    private static final String CHART_DATA = "Chart data";

    private final XSSFWorkbook workbook;
    private final XSSFSheet sheet;
    private final XlsxStyles styles;
    private XlsxChartWriter charts;

    XlsxFigureWriter(XSSFWorkbook workbook, XSSFSheet sheet, XlsxStyles styles) {
        this.workbook = workbook;
        this.sheet = sheet;
        this.styles = styles;
    }

    void write(List<FigureRow> rows, int startRow) {
        sheet.setDisplayGridlines(false);
        IntStream.range(0, GRID_COLUMNS).forEach(column -> sheet.setColumnWidth(column, GRID_CHARS * 256));
        int row = startRow;
        for (FigureRow figures : rows) {
            row += write(figures, row);
        }
    }

    /** @return las filas de la hoja que ocupa, con su aire */
    private int write(FigureRow figures, int row) {
        int height = 0;
        int totalWeight = figures.slots().stream().mapToInt(FigureSlot::weight).sum();
        int weight = 0;
        for (FigureSlot slot : figures.slots()) {
            int from = GRID_COLUMNS * weight / totalWeight;
            weight += slot.weight();
            int to = GRID_COLUMNS * weight / totalWeight;
            height = Math.max(height, write(slot.figure(), new Area(row, from, to)));
        }
        return height;
    }

    /** Donde va una figura en la primera hoja; {@code toColumn} ya no es suya. */
    private record Area(int row, int fromColumn, int toColumn) {
    }

    private int write(ReportFigure figure, Area area) {
        switch (figure) {
            case Tiles tiles -> {
                writeTiles(tiles, area);
                return TILE_ROWS + 1;
            }
            case Donut donut -> charts().write(donut, anchor(area));
            case Bars bars -> charts().write(bars, anchor(area));
            case ProgressBars bars -> charts().write(bars, anchor(area));
            case ProgressCurve curve -> charts().write(curve, anchor(area));
        }
        return CHART_ROWS + 1;
    }

    private XSSFClientAnchor anchor(Area area) {
        return new XSSFClientAnchor(0, 0, 0, 0, area.fromColumn(), area.row(), area.toColumn(), area.row() + CHART_ROWS);
    }

    private void writeTiles(Tiles figure, Area area) {
        for (int line = 0; line < TILE_ROWS; line++) {
            sheet.createRow(area.row() + line);
        }
        int columns = (area.toColumn() - area.fromColumn()) / figure.tiles().size();
        for (int index = 0; index < figure.tiles().size(); index++) {
            Tile tile = figure.tiles().get(index);
            int column = area.fromColumn() + index * columns;
            tileCell(area.row(), column, columns, tile.label(), styles.tileText);
            tileCell(area.row() + 1, column, columns, tile.value(), styles.tileValue);
            tileCell(area.row() + 2, column, columns, tile.note(), styles.tileText);
        }
    }

    private void tileCell(int row, int column, int columns, String text, CellStyle style) {
        Cell cell = sheet.getRow(row).createCell(column);
        cell.setCellValue(text);
        cell.setCellStyle(style);
        if (columns > 1) {
            sheet.addMergedRegion(new CellRangeAddress(row, row, column, column + columns - 1));
        }
    }

    /** La hoja de datos nace con la primera grafica, detras de las demas. */
    private XlsxChartWriter charts() {
        if (charts == null) {
            charts = new XlsxChartWriter(sheet, workbook.createSheet(CHART_DATA), styles);
        }
        return charts;
    }
}
