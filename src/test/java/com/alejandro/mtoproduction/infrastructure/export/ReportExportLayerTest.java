package com.alejandro.mtoproduction.infrastructure.export;

import com.alejandro.mtoproduction.application.dto.export.ExportedReport;
import com.alejandro.mtoproduction.application.dto.export.ReportDocument;
import com.alejandro.mtoproduction.application.dto.export.ReportDocument.Column;
import com.alejandro.mtoproduction.application.dto.export.ReportDocument.Table;
import com.alejandro.mtoproduction.application.dto.export.ReportFormat;
import com.alejandro.mtoproduction.application.dto.export.ReportMediaTypes;
import com.alejandro.mtoproduction.application.dto.export.ReportValue;
import com.alejandro.mtoproduction.application.dto.progress.ProductionDashboardResponse;
import com.alejandro.mtoproduction.application.exception.ValidationException;
import com.alejandro.mtoproduction.application.service.ReportExportService;
import com.alejandro.mtoproduction.application.service.ReportExporter;
import com.alejandro.mtoproduction.configuration.reports.ReportProperties;
import com.alejandro.mtoproduction.support.DashboardSamples;
import com.lowagie.text.pdf.PdfReader;
import com.lowagie.text.pdf.parser.PdfTextExtractor;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.DateUtil;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.apache.poi.xssf.usermodel.XSSFChart;
import org.apache.poi.xssf.usermodel.XSSFSheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import org.openxmlformats.schemas.drawingml.x2006.chart.CTLineChart;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.stream.StreamSupport;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** El panel como fichero, abierto con las mismas librerias que lo escriben: el .xlsx con POI y el PDF con OpenPDF. */
class ReportExportLayerTest {

    /** Ponlo para dejar los dos ficheros en una carpeta y mirarlos: {@code REPORT_SAMPLES_DIR=/tmp ./mvnw test -Dtest=...}. */
    private static final String SAMPLES_DIR = System.getenv("REPORT_SAMPLES_DIR");

    private final ReportExportService exports = exportService();

    @Test
    void theWorkbookCarriesExcelChartsThatReadTheirOwnDataAndEveryTableInItsSheet() throws IOException {
        ExportedReport report = export(DashboardSamples.dashboard(), ReportFormat.XLSX);
        assertEquals("production-dashboard-2026-03-02-2027-07-15-EP6.xlsx", report.fileName());
        assertEquals(ReportMediaTypes.XLSX, report.contentType());

        try (XSSFWorkbook workbook = open(report)) {
            assertEquals(List.of("Dashboard", "Progress by activity", "Progress by track", "Progress by package", "Progress by stage", "Done by month", "Teams",
                    "Chart data"), sheetNames(workbook));
            XSSFSheet dashboard = workbook.getSheetAt(0);
            assertEquals("Generated 30/12/2026 12:15", dashboard.getRow(2).getCell(0).getStringCellValue(), "In the zone of the reports");
            assertEquals("39%", valueUnder(dashboard, "Progress"));
            assertEquals("-8.1 pts", valueUnder(dashboard, "Against the plan"));
            assertEquals("+6.2 pts", valueUnder(dashboard, "Pace"));
            assertEquals("6,980", valueUnder(dashboard, "Hours worked"));

            List<XSSFChart> charts = dashboard.getDrawingPatriarch().getCharts();
            assertEquals(Set.of("Cumulative progress: actual and planned", "Progress by stage", "Progress by track", "Activities by situation: 5 activities",
                    "Activities furthest behind, in %", "Daily reports of the period: 167 reports", "Setting out by month, in units",
                    "Foundation concrete by month, in units", "Pole erection by month, in units", "Person-hours by team"),
                    charts.stream().map(chart -> chart.getTitleText().getString()).collect(Collectors.toSet()));
            CTLineChart curve = charts.getFirst().getCTChart().getPlotArea().getLineChartArray(0);
            assertEquals(2, curve.sizeOfSerArray(), "Actual and planned");
            assertEquals("'Chart data'!$B$3:$B$21", curve.getSerArray(0).getVal().getNumRef().getF(), "A figure changed there moves the line");
            Sheet data = workbook.getSheet("Chart data");
            assertTrue(DateUtil.isCellDateFormatted(data.getRow(12).getCell(0)), "Each point on its day");
            assertEquals(0.3913, data.getRow(12).getCell(1).getNumericCellValue(), 0.00001);
            assertNull(data.getRow(13).getCell(1), "After today there is nothing, which is not zero");
            assertEquals(1d, data.getRow(20).getCell(2).getNumericCellValue());

            Sheet activities = workbook.getSheet("Progress by activity");
            Row wire = rowStarting(activities, "Contact wire stringing");
            assertEquals(List.of("Activity", "Stage", "Unit", "Total", "Done", "Marked by hand", "Progress", "Planned", "Difference (points)", "Situation",
                    "Planned start", "Planned end"), texts(activities.getRow(2)));
            assertEquals(3621.05, wire.getCell(4).getNumericCellValue(), 0.0001, "A number, to add it up");
            assertEquals("Behind", wire.getCell(9).getStringCellValue());
            assertTrue(DateUtil.isCellDateFormatted(wire.getCell(10)), "And a date");
            assertEquals(CellType.BLANK, rowStarting(activities, "Earthing").getCell(7).getCellType(), "Nothing planned is not zero");
            assertEquals("EP6 · Track #58", workbook.getSheet("Progress by track").getRow(5).getCell(0).getStringCellValue(), "Without a name, its id");
        }
    }

    @Test
    void thePdfPrintsTheFiguresAndTheProgressOfEachTrackAndActivityInEnglish() throws IOException {
        ExportedReport report = export(DashboardSamples.dashboard(), ReportFormat.PDF);
        assertEquals("production-dashboard-2026-03-02-2027-07-15-EP6.pdf", report.fileName());

        String printed = printed(report);
        for (String expected : List.of("Production dashboard", "EP6 · 02/03/2026 - 15/07/2027 · progress as of 30/12/2026", "planned by now: 47%", "-8.1 pts",
                "Jul 2027", "at this pace, Oct 2027", "Actual 39%", "Planned 47%", "30 Dec 26", "Progress by stage", "TRACK 1", "Track #58",
                "Activities furthest behind", "56% of 78%", "Pole erection by month", "2,840 h, 61 reports", "1 report", "Progress by activity", "On schedule",
                "Not planned", "Page 1 of ")) {
            assertTrue(printed.contains(expected), "missing " + expected + " in " + printed);
        }
        assertFalse(printed.contains("Marked by hand"), "That column is only in the workbook");
        assertFalse(printed.contains("Progress by package"), "With one package it would say the same again");
        assertFalse(printed.contains("Replanteo"), "The names of the catalogue are in Spanish, and the report in English");
    }

    /** Un paquete sin nada que hacer, sin objetivos y sin partes se exporta igual, y dice que no hay nada. */
    @Test
    void aDashboardWithNothingInItIsStillAReportInBothFormats() throws IOException {
        String printed = printed(export(DashboardSamples.empty(), ReportFormat.PDF));
        assertTrue(printed.contains("Package #99"), printed);
        assertTrue(printed.contains("nothing planned"), printed);
        assertTrue(printed.contains("Nothing to show"), printed);
        try (XSSFWorkbook workbook = open(export(DashboardSamples.empty(), ReportFormat.XLSX))) {
            assertEquals("-", valueUnder(workbook.getSheetAt(0), "Progress"));
            assertEquals("Nothing to show", workbook.getSheet("Progress by track").getRow(3).getCell(0).getStringCellValue());
        }
    }

    @Test
    void aFormatIsReadInAnyCaseAndAnUnknownOneSaysWhichThereAre() {
        assertEquals(ReportFormat.JSON, ReportFormat.of(null));
        assertEquals(ReportFormat.XLSX, ReportFormat.of(" xlsx "));
        assertTrue(assertThrows(ValidationException.class, () -> ReportFormat.of("csv")).getMessage().contains("xlsx, pdf"));
        assertThrows(IllegalArgumentException.class, () -> exports.exportDashboard(DashboardSamples.dashboard(), ReportFormat.JSON));
    }

    /** Un formato sin quien lo escriba, o con dos, no deja arrancar; ni una fila que no cuadra con sus columnas, escribirse. */
    @Test
    void whatCannotBeWrittenFailsWhereItIsMade() {
        assertThrows(Exception.class, () -> exportServiceWith(XlsxReportExporter.class).close(), "Nobody writes the PDF");
        assertThrows(IllegalArgumentException.class, () -> new Table(List.of(new Column("One", 1)), List.of(List.of(ReportValue.count(1), ReportValue.count(2)))));
        assertThrows(IllegalArgumentException.class, () -> new ReportProperties("Jerusalem"));
    }

    // ------------------------------------------------------------------------------------- ayudas

    private ExportedReport export(ProductionDashboardResponse dashboard, ReportFormat format) throws IOException {
        ExportedReport report = exports.exportDashboard(dashboard, format);
        if (SAMPLES_DIR != null) {
            Files.write(Path.of(SAMPLES_DIR, report.fileName()), report.content());
        }
        return report;
    }

    private static XSSFWorkbook open(ExportedReport report) throws IOException {
        return (XSSFWorkbook) WorkbookFactory.create(new ByteArrayInputStream(report.content()));
    }

    private static List<String> sheetNames(XSSFWorkbook workbook) {
        return IntStream.range(0, workbook.getNumberOfSheets()).mapToObj(workbook::getSheetName).toList();
    }

    private static List<String> texts(Row row) {
        return StreamSupport.stream(row.spliterator(), false).map(Cell::getStringCellValue).toList();
    }

    private static Row rowStarting(Sheet sheet, String text) {
        return StreamSupport.stream(sheet.spliterator(), false)
                .filter(row -> row.getCell(0) != null && row.getCell(0).getCellType() == CellType.STRING && row.getCell(0).getStringCellValue().equals(text))
                .findFirst().orElseThrow(() -> new AssertionError("No row starts with " + text));
    }

    /** La cifra de una tarjeta: lo que hay en la celda de debajo de su etiqueta. */
    private static String valueUnder(Sheet sheet, String label) {
        for (Row row : sheet) {
            for (Cell cell : row) {
                if (cell.getCellType() == CellType.STRING && cell.getStringCellValue().equals(label)) {
                    return sheet.getRow(row.getRowNum() + 1).getCell(cell.getColumnIndex()).getStringCellValue();
                }
            }
        }
        throw new AssertionError("No tile says " + label);
    }

    private static String printed(ExportedReport report) throws IOException {
        StringBuilder text = new StringBuilder();
        try (PdfReader reader = new PdfReader(report.content())) {
            for (int page = 1; page <= reader.getNumberOfPages(); page++) {
                text.append(new PdfTextExtractor(reader).getTextFromPage(page)).append('\n');
            }
        }
        return text.toString();
    }

    private static ReportExportService exportService() {
        return exportServiceWith(XlsxReportExporter.class, PdfReportExporter.class).getBean(ReportExportService.class);
    }

    /** La implementacion es package-private en su capa: se monta como lo hace la aplicacion. */
    @SafeVarargs
    private static AnnotationConfigApplicationContext exportServiceWith(Class<? extends ReportExporter>... exporters) {
        AnnotationConfigApplicationContext context = new AnnotationConfigApplicationContext();
        context.registerBean(ReportProperties.class, () -> new ReportProperties(null));
        List.of(exporters).forEach(exporter -> context.registerBean(exporter));
        try {
            context.register(Class.forName("com.alejandro.mtoproduction.application.service.impl.ReportExportServiceImpl"));
        } catch (ClassNotFoundException missing) {
            throw new AssertionError(missing);
        }
        context.refresh();
        return context;
    }
}
