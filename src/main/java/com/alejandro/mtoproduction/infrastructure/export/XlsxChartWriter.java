package com.alejandro.mtoproduction.infrastructure.export;

import com.alejandro.mtoproduction.application.dto.export.ReportFigure.Bars;
import com.alejandro.mtoproduction.application.dto.export.ReportFigure.CurvePoint;
import com.alejandro.mtoproduction.application.dto.export.ReportFigure.Donut;
import com.alejandro.mtoproduction.application.dto.export.ReportFigure.Orientation;
import com.alejandro.mtoproduction.application.dto.export.ReportFigure.ProgressBar;
import com.alejandro.mtoproduction.application.dto.export.ReportFigure.ProgressBars;
import com.alejandro.mtoproduction.application.dto.export.ReportFigure.ProgressCurve;
import com.alejandro.mtoproduction.application.dto.export.ReportFigure.Slice;
import com.alejandro.mtoproduction.application.dto.export.ReportTone;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.util.CellRangeAddress;
import org.apache.poi.xddf.usermodel.PresetLineDash;
import org.apache.poi.xddf.usermodel.XDDFColor;
import org.apache.poi.xddf.usermodel.XDDFLineProperties;
import org.apache.poi.xddf.usermodel.XDDFPresetLineDash;
import org.apache.poi.xddf.usermodel.XDDFSolidFillProperties;
import org.apache.poi.xddf.usermodel.chart.AxisCrosses;
import org.apache.poi.xddf.usermodel.chart.AxisOrientation;
import org.apache.poi.xddf.usermodel.chart.AxisPosition;
import org.apache.poi.xddf.usermodel.chart.BarDirection;
import org.apache.poi.xddf.usermodel.chart.BarGrouping;
import org.apache.poi.xddf.usermodel.chart.ChartTypes;
import org.apache.poi.xddf.usermodel.chart.DisplayBlanks;
import org.apache.poi.xddf.usermodel.chart.LegendPosition;
import org.apache.poi.xddf.usermodel.chart.MarkerStyle;
import org.apache.poi.xddf.usermodel.chart.XDDFBarChartData;
import org.apache.poi.xddf.usermodel.chart.XDDFCategoryAxis;
import org.apache.poi.xddf.usermodel.chart.XDDFCategoryDataSource;
import org.apache.poi.xddf.usermodel.chart.XDDFChartData;
import org.apache.poi.xddf.usermodel.chart.XDDFDataSourcesFactory;
import org.apache.poi.xddf.usermodel.chart.XDDFDateAxis;
import org.apache.poi.xddf.usermodel.chart.XDDFDoughnutChartData;
import org.apache.poi.xddf.usermodel.chart.XDDFLineChartData;
import org.apache.poi.xddf.usermodel.chart.XDDFNumericalDataSource;
import org.apache.poi.xddf.usermodel.chart.XDDFValueAxis;
import org.apache.poi.xssf.usermodel.XSSFChart;
import org.apache.poi.xssf.usermodel.XSSFClientAnchor;
import org.apache.poi.xssf.usermodel.XSSFSheet;
import org.apache.xmlbeans.XmlCursor;
import org.openxmlformats.schemas.drawingml.x2006.chart.CTBarChart;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Function;

/**
 * Las graficas del .xlsx, que son de Excel: sus datos van en una hoja aparte, una tabla por grafica, y la grafica los lee
 * de alli. Quien reciba el libro puede cambiar el tipo, copiarla a una presentacion o corregir una cifra.
 */
final class XlsxChartWriter {

    private static final int HOLE_SIZE = 62;
    private static final int GAP_WIDTH = 45;
    private static final double TITLE_POINTS = 11;
    private static final double LINE_POINTS = 2.25;
    private static final String PERCENT = "0%";
    private static final String DAY = "d mmm yy";
    private static final String CHART_NAMESPACE = "http://schemas.openxmlformats.org/drawingml/2006/chart";

    private final XSSFSheet sheet;
    private final XSSFSheet data;
    private final XlsxStyles styles;
    private int nextRow;

    XlsxChartWriter(XSSFSheet sheet, XSSFSheet data, XlsxStyles styles) {
        this.sheet = sheet;
        this.data = data;
        this.styles = styles;
        data.setColumnWidth(0, 34 * 256);
    }

    /** Una columna de datos y como se pinta; un valor nulo es una celda vacia. */
    private record DataSeries(String name, ReportTone tone, List<? extends Number> values) {
    }

    /** Donde quedaron los datos de una grafica en su hoja. */
    private record DataTable(int firstRow, int lastRow) {

        private CellRangeAddress column(int column) {
            return new CellRangeAddress(firstRow, lastRow, column, column);
        }
    }

    void write(Donut figure, XSSFClientAnchor anchor) {
        List<Slice> slices = figure.slices();
        DataTable table = writeData(figure.title(), slices.stream().map(Slice::label).toList(), this::writeName,
                List.of(new DataSeries(figure.title(), null, slices.stream().map(Slice::value).toList())), styles.integer);
        XSSFChart chart = chart(figure.title() + ": " + figure.center() + " " + figure.caption(), anchor, true);
        XDDFDoughnutChartData doughnut = (XDDFDoughnutChartData) chart.createData(ChartTypes.DOUGHNUT, null, null);
        doughnut.setHoleSize(HOLE_SIZE);
        // Un anillo colorea sus trozos, no su serie.
        doughnut.setVaryColors(true);
        XDDFChartData.Series series = doughnut.addSeries(categories(table), values(table, 1));
        series.setTitle(figure.title(), null);
        for (int index = 0; index < slices.size(); index++) {
            series.getDataPoint(index).setFillProperties(fill(slices.get(index).tone()));
        }
        chart.plot(doughnut);
    }

    void write(Bars figure, XSSFClientAnchor anchor) {
        List<DataSeries> series = figure.series().stream().map(one -> new DataSeries(one.name(), one.tone(), one.values())).toList();
        writeBars(figure.title(), figure.categories(), series, figure.orientation(), figure.stacked(), styles.integer, anchor);
    }

    /** Lo hecho y lo previsto de cada fila, una barra debajo de otra: Excel no tiene una marca encima de una barra. */
    void write(ProgressBars figure, XSSFClientAnchor anchor) {
        List<DataSeries> series = withPlanned(figure.anyPlanned(), "Done", "Planned by now", figure.rows(), ProgressBar::done, ProgressBar::planned);
        writeBars(figure.title(), figure.rows().stream().map(ProgressBar::name).toList(), series, Orientation.HORIZONTAL, false, styles.ratio, anchor);
    }

    void write(ProgressCurve figure, XSSFClientAnchor anchor) {
        List<DataSeries> series = withPlanned(figure.anyPlanned(), "Actual", "Planned", figure.points(), CurvePoint::done, CurvePoint::planned);
        DataTable table = writeData(figure.title(), figure.points().stream().map(CurvePoint::date).toList(), this::writeDay, series, styles.ratio);
        XSSFChart chart = chart(figure.title(), anchor, series.size() > 1);
        // Lo real se acaba hoy: despues no hay nada, que no es lo mismo que cero.
        chart.displayBlanksAs(DisplayBlanks.GAP);
        // De fechas, para que cada punto caiga en su dia: no estan a la misma distancia unos de otros.
        XDDFDateAxis dateAxis = chart.createDateAxis(AxisPosition.BOTTOM);
        dateAxis.setNumberFormat(DAY);
        XDDFValueAxis valueAxis = chart.createValueAxis(AxisPosition.LEFT);
        valueAxis.setCrosses(AxisCrosses.AUTO_ZERO);
        percentAxis(valueAxis);
        XDDFLineChartData lines = (XDDFLineChartData) chart.createData(ChartTypes.LINE, dateAxis, valueAxis);
        lines.setVaryColors(false);
        for (int index = 0; index < series.size(); index++) {
            XDDFLineChartData.Series line = (XDDFLineChartData.Series) lines.addSeries(values(table, 0), values(table, index + 1));
            line.setTitle(series.get(index).name(), null);
            line.setSmooth(false);
            line.setMarkerStyle(MarkerStyle.NONE);
            line.setLineProperties(line(series.get(index).tone()));
        }
        chart.plot(lines);
    }

    private static <T> List<DataSeries> withPlanned(boolean planned, String doneName, String plannedName, List<T> rows,
                                                    Function<T, ? extends Number> done, Function<T, ? extends Number> expected) {
        // Con listas que admiten nulos: un hueco es un dato que no hay.
        List<DataSeries> series = new ArrayList<>(List.of(new DataSeries(doneName, ReportTone.DONE, new ArrayList<>(rows.stream().map(done).toList()))));
        if (planned) {
            series.add(new DataSeries(plannedName, ReportTone.PLANNED, new ArrayList<>(rows.stream().map(expected).toList())));
        }
        return series;
    }

    private void writeBars(String title, List<String> categories, List<DataSeries> series, Orientation orientation, boolean stacked,
                           CellStyle style, XSSFClientAnchor anchor) {
        if (categories.isEmpty()) {
            return;
        }
        DataTable table = writeData(title, categories, this::writeName, series, style);
        XSSFChart chart = chart(title, anchor, series.size() > 1);
        boolean horizontal = orientation == Orientation.HORIZONTAL;
        XDDFCategoryAxis categoryAxis = chart.createCategoryAxis(horizontal ? AxisPosition.LEFT : AxisPosition.BOTTOM);
        XDDFValueAxis valueAxis = chart.createValueAxis(horizontal ? AxisPosition.BOTTOM : AxisPosition.LEFT);
        valueAxis.setCrosses(AxisCrosses.AUTO_ZERO);
        valueAxis.setMinimum(0);
        if (style == styles.ratio) {
            percentAxis(valueAxis);
        }
        if (horizontal) {
            // Excel pone la primera categoria abajo; asi se lee de arriba abajo, como la tabla.
            categoryAxis.setOrientation(AxisOrientation.MAX_MIN);
            valueAxis.setCrosses(AxisCrosses.MAX);
        }
        XDDFBarChartData bars = (XDDFBarChartData) chart.createData(ChartTypes.BAR, categoryAxis, valueAxis);
        bars.setBarDirection(horizontal ? BarDirection.BAR : BarDirection.COL);
        bars.setBarGrouping(stacked ? BarGrouping.STACKED : BarGrouping.CLUSTERED);
        bars.setGapWidth(GAP_WIDTH);
        bars.setVaryColors(false);
        for (int index = 0; index < series.size(); index++) {
            XDDFChartData.Series drawn = bars.addSeries(categories(table), values(table, index + 1));
            drawn.setTitle(series.get(index).name(), null);
            drawn.setFillProperties(fill(series.get(index).tone()));
        }
        chart.plot(bars);
        if (stacked) {
            overlapBars(chart);
        }
    }

    private static void percentAxis(XDDFValueAxis axis) {
        axis.setMinimum(0);
        axis.setMaximum(1);
        axis.setNumberFormat(PERCENT);
    }

    /**
     * Que los trozos de una barra apilada caigan uno encima de otro. Se escribe a mano porque el esquema reducido de POI
     * ({@code poi-ooxml-lite}) no trae el tipo de {@code c:overlap} y {@code setOverlap} falla al buscarlo; el completo son
     * dieciseis megas mas en la imagen por una sola propiedad. Va delante de los ejes, que es su sitio en el esquema.
     */
    private static void overlapBars(XSSFChart chart) {
        CTBarChart bars = chart.getCTChart().getPlotArea().getBarChartArray(0);
        try (XmlCursor cursor = bars.newCursor()) {
            cursor.toChild(CHART_NAMESPACE, "axId");
            cursor.beginElement("overlap", CHART_NAMESPACE);
            cursor.insertAttributeWithValue("val", "100");
        }
    }

    private XSSFChart chart(String title, XSSFClientAnchor anchor, boolean withLegend) {
        XSSFChart chart = sheet.createDrawingPatriarch().createChart(anchor);
        chart.setTitleText(title);
        chart.getTitle().getBody().getParagraphs().forEach(paragraph -> paragraph.getTextRuns().forEach(run -> run.setFontSize(TITLE_POINTS)));
        chart.setTitleOverlay(false);
        if (withLegend) {
            chart.getOrAddLegend().setPosition(LegendPosition.BOTTOM);
        }
        return chart;
    }

    /** Los datos de una grafica: su titulo, los nombres de las series y una fila por categoria. */
    private <T> DataTable writeData(String title, List<T> categories, BiConsumer<Cell, T> writeCategory, List<DataSeries> series, CellStyle style) {
        write(data.createRow(nextRow).createCell(0), title, styles.label);
        Row header = data.createRow(nextRow + 1);
        for (int index = 0; index < series.size(); index++) {
            write(header.createCell(index + 1), series.get(index).name(), styles.tableHeader);
        }
        int first = nextRow + 2;
        for (int category = 0; category < categories.size(); category++) {
            Row row = data.createRow(first + category);
            writeCategory.accept(row.createCell(0), categories.get(category));
            for (int index = 0; index < series.size(); index++) {
                Number value = series.get(index).values().get(category);
                if (value != null) {
                    Cell cell = row.createCell(index + 1);
                    cell.setCellValue(value.doubleValue());
                    cell.setCellStyle(style);
                }
            }
        }
        DataTable table = new DataTable(first, first + categories.size() - 1);
        nextRow = table.lastRow() + 2;
        return table;
    }

    private void writeName(Cell cell, String name) {
        write(cell, name, styles.text);
    }

    private void writeDay(Cell cell, LocalDate day) {
        cell.setCellValue(day);
        cell.setCellStyle(styles.date);
    }

    private static void write(Cell cell, String text, CellStyle style) {
        cell.setCellValue(text);
        cell.setCellStyle(style);
    }

    private XDDFCategoryDataSource categories(DataTable table) {
        return XDDFDataSourcesFactory.fromStringCellRange(data, table.column(0));
    }

    private XDDFNumericalDataSource<Double> values(DataTable table, int column) {
        return XDDFDataSourcesFactory.fromNumericCellRange(data, table.column(column));
    }

    /** Lo previsto, a trazos: se distingue de lo real tambien impreso en blanco y negro. */
    private static XDDFLineProperties line(ReportTone tone) {
        XDDFLineProperties line = new XDDFLineProperties(fill(tone));
        line.setWidth(LINE_POINTS);
        if (tone == ReportTone.PLANNED) {
            line.setPresetDash(new XDDFPresetLineDash(PresetLineDash.DASH));
        }
        return line;
    }

    private static XDDFSolidFillProperties fill(ReportTone tone) {
        int rgb = tone.rgb();
        return new XDDFSolidFillProperties(XDDFColor.from(new byte[] {(byte) (rgb >> 16), (byte) (rgb >> 8), (byte) rgb}));
    }
}
