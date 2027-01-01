package com.alejandro.mtoproduction.infrastructure.export;

import com.alejandro.mtoproduction.application.dto.export.ExportedReport;
import com.alejandro.mtoproduction.application.dto.export.ReportDocument;
import com.alejandro.mtoproduction.application.dto.export.ReportFormat;
import com.alejandro.mtoproduction.application.dto.export.ReportMediaTypes;
import com.alejandro.mtoproduction.application.dto.export.ReportValue;
import com.alejandro.mtoproduction.application.service.ReportExporter;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.PrintSetup;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.util.CellRangeAddress;
import org.apache.poi.ss.util.WorkbookUtil;
import org.apache.poi.xssf.usermodel.XSSFSheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Component;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.RoundingMode;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.stream.IntStream;

/**
 * Escribe el informe como un .xlsx con POI, que solo se conoce en este paquete: las figuras en la primera hoja, cada tabla
 * en la suya, con sus encabezados congelados y su autofiltro, y al final los datos de las graficas. Las fechas son fechas y
 * los numeros, numeros: el fichero se entrega y se trabaja con el.
 */
@Component
class XlsxReportExporter implements ReportExporter {

    /** POI mide el ancho de columna en 1/256 de caracter de la fuente por defecto. */
    private static final int WIDTH_UNIT = 256;
    private static final int MIN_COLUMN_CHARS = 9;
    private static final int MAX_COLUMN_CHARS = 60;
    private static final int PADDING_CHARS = 2;
    /** Para Excel, un cero son todas las paginas de alto que hagan falta. */
    private static final short ANY_HEIGHT = 0;
    private static final short ONE_PAGE = 1;
    private static final int TABLE_HEADER_ROW = 2;
    private static final DateTimeFormatter TIMESTAMP = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

    @Override
    public ReportFormat format() {
        return ReportFormat.XLSX;
    }

    @Override
    public ExportedReport export(ReportDocument document) {
        // El libro y sus estilos nacen y mueren aqui: en un campo los compartirian todas las peticiones.
        try (XSSFWorkbook workbook = new XSSFWorkbook()) {
            XlsxStyles styles = new XlsxStyles(workbook);
            XSSFSheet sheet = workbook.createSheet(WorkbookUtil.createSafeSheetName(document.sheetName()));
            int nextRow = writeHeader(sheet, styles, document);
            for (ReportDocument.Appendix appendix : document.appendices()) {
                writeAppendix(workbook.createSheet(WorkbookUtil.createSafeSheetName(appendix.title())), styles, document, appendix);
            }
            // Detras de las tablas: la hoja con los datos de las graficas es la ultima, que es donde menos estorba.
            new XlsxFigureWriter(workbook, sheet, styles).write(document.figures(), nextRow);
            // Las figuras se miran juntas: en una pagina, aunque sea a menor escala.
            fitToOnePageWide(sheet, ONE_PAGE);

            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            workbook.write(bytes);
            return new ExportedReport(document.fileBaseName() + ".xlsx", ReportMediaTypes.XLSX, bytes.toByteArray());
        } catch (IOException exception) {
            // En memoria no falla; queda por si POI la lanza al serializar el paquete.
            throw new IllegalStateException("The " + document.fileBaseName() + " workbook could not be written", exception);
        }
    }

    /** @return la primera fila libre, con su aire */
    private static int writeHeader(XSSFSheet sheet, XlsxStyles styles, ReportDocument document) {
        writeText(sheet.createRow(0), document.title(), styles.title);
        writeText(sheet.createRow(1), document.subtitle(), styles.subtitle);
        writeText(sheet.createRow(2), "Generated " + TIMESTAMP.format(document.generatedAt()), styles.subtitle);
        return 4;
    }

    private static void writeAppendix(XSSFSheet sheet, XlsxStyles styles, ReportDocument document, ReportDocument.Appendix appendix) {
        ReportDocument.Table table = appendix.table();
        writeText(sheet.createRow(0), document.title() + " — " + appendix.title(), styles.title);
        Row header = sheet.createRow(TABLE_HEADER_ROW);
        for (int column = 0; column < table.columns().size(); column++) {
            Cell cell = header.createCell(column);
            cell.setCellValue(table.columns().get(column).header());
            cell.setCellStyle(styles.tableHeader);
            sheet.setColumnWidth(column, charsOf(table, column) * WIDTH_UNIT);
        }
        int rowIndex = TABLE_HEADER_ROW + 1;
        for (List<ReportValue> values : table.rows()) {
            Row row = sheet.createRow(rowIndex++);
            IntStream.range(0, values.size()).forEach(column -> writeValue(row.createCell(column), values.get(column), styles));
        }
        sheet.createFreezePane(0, TABLE_HEADER_ROW + 1);
        // Sin filas, el rango es la propia fila de encabezados: uno que acabe antes de empezar es una excepcion.
        sheet.setAutoFilter(new CellRangeAddress(TABLE_HEADER_ROW, TABLE_HEADER_ROW + table.rows().size(), 0, table.columns().size() - 1));
        if (table.rows().isEmpty()) {
            // Un libro con solo los encabezados se lee como un fichero truncado.
            writeText(sheet.createRow(rowIndex), "Nothing to show", styles.note);
        }
        fitToOnePageWide(sheet, ANY_HEIGHT);
        sheet.setRepeatingRows(new CellRangeAddress(TABLE_HEADER_ROW, TABLE_HEADER_ROW, -1, -1));
    }

    /** Al imprimir la hoja, todas sus columnas en una pagina, y de alto las paginas que se digan. */
    private static void fitToOnePageWide(XSSFSheet sheet, short pagesTall) {
        PrintSetup print = sheet.getPrintSetup();
        print.setPaperSize(PrintSetup.A4_PAPERSIZE);
        print.setLandscape(true);
        print.setFitWidth((short) 1);
        print.setFitHeight(pagesTall);
        sheet.setFitToPage(true);
    }

    private static void writeText(Row row, String text, CellStyle style) {
        Cell cell = row.createCell(0);
        cell.setCellValue(text);
        cell.setCellStyle(style);
    }

    private static void writeValue(Cell cell, ReportValue value, XlsxStyles styles) {
        switch (value) {
            case ReportValue.Empty ignored -> cell.setBlank();
            case ReportValue.Text text -> {
                cell.setCellValue(text.value());
                cell.setCellStyle(styles.text);
            }
            case ReportValue.Count count -> {
                cell.setCellValue(count.value());
                cell.setCellStyle(styles.integer);
            }
            case ReportValue.Decimal decimal -> {
                cell.setCellValue(decimal.value().doubleValue());
                cell.setCellStyle(styles.decimal(decimal.scale()));
            }
            case ReportValue.Ratio ratio -> {
                cell.setCellValue(ratio.value().doubleValue());
                cell.setCellStyle(styles.ratio);
            }
            case ReportValue.Date date -> {
                cell.setCellValue(date.value());
                cell.setCellStyle(styles.date);
            }
        }
    }

    /**
     * El ancho de una columna, contando los caracteres de lo que lleva. {@code autoSizeColumn} necesita las fuentes de la
     * maquina, que la imagen del servicio no trae.
     */
    private static int charsOf(ReportDocument.Table table, int column) {
        int longest = table.rows().stream().mapToInt(row -> displayLength(row.get(column))).max().orElse(0);
        return Math.clamp(Math.max(longest, table.columns().get(column).header().length()) + PADDING_CHARS, MIN_COLUMN_CHARS, MAX_COLUMN_CHARS);
    }

    private static int displayLength(ReportValue value) {
        return switch (value) {
            case ReportValue.Empty ignored -> 0;
            case ReportValue.Text text -> text.value().length();
            case ReportValue.Count count -> String.valueOf(count.value()).length();
            case ReportValue.Decimal decimal -> decimal.value().setScale(decimal.scale(), RoundingMode.HALF_UP).toPlainString().length();
            case ReportValue.Ratio ignored -> 7;
            case ReportValue.Date ignored -> 10;
        };
    }
}
