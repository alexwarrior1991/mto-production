package com.alejandro.mtoproduction.infrastructure.export;

import com.alejandro.mtoproduction.application.dto.export.ExportedReport;
import com.alejandro.mtoproduction.application.dto.export.ReportDocument;
import com.alejandro.mtoproduction.application.dto.export.ReportFormat;
import com.alejandro.mtoproduction.application.dto.export.ReportMediaTypes;
import com.alejandro.mtoproduction.application.dto.export.ReportValue;
import com.alejandro.mtoproduction.application.service.ReportExporter;
import com.lowagie.text.Document;
import com.lowagie.text.DocumentException;
import com.lowagie.text.Element;
import com.lowagie.text.Font;
import com.lowagie.text.PageSize;
import com.lowagie.text.Paragraph;
import com.lowagie.text.Phrase;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfWriter;
import org.springframework.stereotype.Component;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.math.RoundingMode;
import java.time.format.DateTimeFormatter;
import java.util.List;

/**
 * Escribe el informe como un PDF con OpenPDF, que solo se conoce en este paquete. A4 apaisado: la cabecera de la marca,
 * las figuras por filas y las tablas que se imprimen, seguidas; la cabecera de cada tabla se repite en cada pagina y el pie
 * lleva el numero de pagina.
 */
@Component
class PdfReportExporter implements ReportExporter {

    private static final float SIDE_MARGIN = 28f;
    private static final float TOP_MARGIN = 32f;
    /** Deja sitio al pie, que se pinta por debajo del area de texto. */
    private static final float BOTTOM_MARGIN = 40f;
    private static final float SPACING = 10f;
    private static final float CELL_PADDING = 3f;
    private static final Color CELL_BORDER = new Color(0xC9, 0xD8, 0xCF);
    /** Una raya, no un hueco: en papel, una celda vacia no se distingue de una celda perdida. */
    private static final String EMPTY_MARK = "\u2014";

    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final DateTimeFormatter TIMESTAMP = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

    @Override
    public ReportFormat format() {
        return ReportFormat.PDF;
    }

    @Override
    public ExportedReport export(ReportDocument document) {
        Document pdf = new Document(PageSize.A4.rotate(), SIDE_MARGIN, SIDE_MARGIN, TOP_MARGIN, BOTTOM_MARGIN);
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try {
            PdfWriter writer = PdfWriter.getInstance(pdf, bytes);
            // Antes de open(), que es quien dispara onOpenDocument: alli el pie reserva el hueco del total de paginas.
            writer.setPageEvent(new PdfReportFooter(TIMESTAMP.format(document.generatedAt())));
            // Una figura que no cabe salta de pagina, y lo que va detras la sigue en vez de adelantarla.
            writer.setStrictImageSequence(true);
            pdf.open();
            write(pdf, writer, document);
            // close() vuelca el final del fichero: leer los bytes antes daria un PDF truncado.
            pdf.close();
        } catch (DocumentException exception) {
            throw new IllegalStateException("The " + document.fileBaseName() + " PDF could not be written", exception);
        }
        return new ExportedReport(document.fileBaseName() + ".pdf", ReportMediaTypes.PDF, bytes.toByteArray());
    }

    private static void write(Document pdf, PdfWriter writer, ReportDocument document) throws DocumentException {
        PdfFigureWriter figures = new PdfFigureWriter(pdf, writer);
        figures.writeBanner(document.title(), document.subtitle(), TIMESTAMP.format(document.generatedAt()));
        for (ReportDocument.FigureRow row : document.figures()) {
            figures.write(row);
        }
        for (ReportDocument.Appendix appendix : document.appendices()) {
            if (appendix.printed()) {
                Paragraph title = new Paragraph(appendix.title(), ReportFonts.SECTION);
                title.setSpacingAfter(SPACING / 2);
                pdf.add(title);
                pdf.add(table(appendix.table()));
            }
        }
    }

    private static PdfPTable table(ReportDocument.Table source) throws DocumentException {
        List<ReportDocument.Column> printed = source.columns().stream().filter(ReportDocument.Column::printed).toList();
        PdfPTable table = new PdfPTable(printed.size());
        table.setWidthPercentage(100);
        table.setWidths(printed.stream().mapToInt(ReportDocument.Column::printWeight).toArray());
        // Antes de añadir ninguna celda: es lo que hace que la cabecera se repita en cada pagina.
        table.setHeaderRows(1);
        table.setSpacingAfter(SPACING);
        for (ReportDocument.Column column : printed) {
            PdfPCell cell = cell(column.header(), ReportFonts.TABLE_HEADER, Element.ALIGN_CENTER);
            cell.setBackgroundColor(PdfCanvas.BRAND_SOFT);
            table.addCell(cell);
        }
        if (source.rows().isEmpty()) {
            PdfPCell note = cell("Nothing to show", ReportFonts.NOTE, Element.ALIGN_CENTER);
            note.setColspan(printed.size());
            table.addCell(note);
        }
        for (List<ReportValue> row : source.rows()) {
            for (int column = 0; column < row.size(); column++) {
                if (source.columns().get(column).printed()) {
                    table.addCell(cell(render(row.get(column)), ReportFonts.CELL, alignment(row.get(column))));
                }
            }
        }
        return table;
    }

    private static PdfPCell cell(String text, Font font, int alignment) {
        PdfPCell cell = new PdfPCell(new Phrase(text, font));
        cell.setPadding(CELL_PADDING);
        cell.setHorizontalAlignment(alignment);
        cell.setBorderColor(CELL_BORDER);
        return cell;
    }

    private static String render(ReportValue value) {
        return switch (value) {
            case ReportValue.Empty ignored -> EMPTY_MARK;
            case ReportValue.Text text -> text.value();
            case ReportValue.Count count -> String.valueOf(count.value());
            case ReportValue.Decimal decimal -> decimal.value().setScale(decimal.scale(), RoundingMode.HALF_UP).toPlainString();
            case ReportValue.Ratio ratio -> ratio.value().movePointRight(2).setScale(1, RoundingMode.HALF_UP).toPlainString() + " %";
            case ReportValue.Date date -> DATE.format(date.value());
        };
    }

    /** Sale del tipo del valor: asi ninguna tabla puede contradecir al dato. */
    private static int alignment(ReportValue value) {
        return switch (value) {
            case ReportValue.Count ignored -> Element.ALIGN_RIGHT;
            case ReportValue.Decimal ignored -> Element.ALIGN_RIGHT;
            case ReportValue.Ratio ignored -> Element.ALIGN_RIGHT;
            case ReportValue.Date ignored -> Element.ALIGN_CENTER;
            case ReportValue.Empty ignored -> Element.ALIGN_CENTER;
            case ReportValue.Text ignored -> Element.ALIGN_LEFT;
        };
    }
}
