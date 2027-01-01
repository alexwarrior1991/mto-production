package com.alejandro.mtoproduction.infrastructure.export;

import com.lowagie.text.Document;
import com.lowagie.text.pdf.PdfContentByte;
import com.lowagie.text.pdf.PdfPageEventHelper;
import com.lowagie.text.pdf.PdfTemplate;
import com.lowagie.text.pdf.PdfWriter;

/**
 * El pie de cada pagina: cuando se genero, a la izquierda, y «Page N of M», a la derecha. El total no se sabe hasta el
 * final, asi que en cada pagina se deja un hueco (un {@link PdfTemplate}) que se rellena al cerrar el documento.
 */
class PdfReportFooter extends PdfPageEventHelper {

    /** Ancho del hueco del total: caben cuatro digitos de sobra a este cuerpo. */
    private static final float TOTAL_WIDTH = 24f;
    private static final float TOTAL_HEIGHT = 10f;
    private static final float BASELINE_BELOW_TEXT_AREA = 16f;

    private final String generatedAt;

    private PdfTemplate total;
    private int pages;

    PdfReportFooter(String generatedAt) {
        this.generatedAt = generatedAt;
    }

    @Override
    public void onOpenDocument(PdfWriter writer, Document document) {
        total = writer.getDirectContent().createTemplate(TOTAL_WIDTH, TOTAL_HEIGHT);
    }

    @Override
    public void onEndPage(PdfWriter writer, Document document) {
        pages = writer.getPageNumber();

        // Solo se pinta contra el contenido directo del writer. Un document.add() desde un evento de
        // pagina reentra en la composicion y corrompe la salida.
        PdfContentByte canvas = writer.getDirectContent();
        float baseline = document.bottom() - BASELINE_BELOW_TEXT_AREA;

        canvas.saveState();
        canvas.beginText();
        canvas.setFontAndSize(ReportFonts.FOOTER_BASE, ReportFonts.FOOTER_SIZE);
        canvas.setTextMatrix(document.left(), baseline);
        canvas.showText("Generated " + generatedAt);
        canvas.endText();

        String page = "Page " + pages + " of ";
        float pageWidth = ReportFonts.FOOTER_BASE.getWidthPoint(page, ReportFonts.FOOTER_SIZE);

        canvas.beginText();
        canvas.setFontAndSize(ReportFonts.FOOTER_BASE, ReportFonts.FOOTER_SIZE);
        canvas.setTextMatrix(document.right() - pageWidth - TOTAL_WIDTH, baseline);
        canvas.showText(page);
        canvas.endText();
        canvas.addTemplate(total, document.right() - TOTAL_WIDTH, baseline);
        canvas.restoreState();
    }

    @Override
    public void onCloseDocument(PdfWriter writer, Document document) {
        total.beginText();
        total.setFontAndSize(ReportFonts.FOOTER_BASE, ReportFonts.FOOTER_SIZE);
        total.setTextMatrix(0, 0);
        total.showText(String.valueOf(pages));
        total.endText();
    }
}
