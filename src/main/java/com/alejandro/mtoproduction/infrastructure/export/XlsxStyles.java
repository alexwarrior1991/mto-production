package com.alejandro.mtoproduction.infrastructure.export;

import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.DataFormat;
import org.apache.poi.ss.usermodel.FillPatternType;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.HorizontalAlignment;
import org.apache.poi.ss.usermodel.IndexedColors;
import org.apache.poi.ss.usermodel.VerticalAlignment;
import org.apache.poi.xssf.usermodel.XSSFColor;
import org.apache.poi.xssf.usermodel.XSSFFont;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

import java.awt.Color;
import java.util.HashMap;
import java.util.Map;

/**
 * Los estilos del libro, creados una sola vez: un .xlsx admite 64.000 y uno por celda los agota. Viven dentro de una
 * exportacion, nunca en un campo del componente, porque un {@code CellStyle} pertenece a su libro.
 */
final class XlsxStyles {

    private static final int BRAND = 0x0A5531;
    private static final int MUTED = 0x5F6F67;

    private final XSSFWorkbook workbook;
    private final DataFormat dataFormat;
    private final Map<Integer, CellStyle> decimals = new HashMap<>();

    final CellStyle title;
    final CellStyle subtitle;
    final CellStyle label;
    final CellStyle tableHeader;
    final CellStyle text;
    final CellStyle integer;
    final CellStyle ratio;
    final CellStyle date;
    final CellStyle note;
    /** Las cifras sueltas del panel: su etiqueta y lo que la explica, en gris, y el valor grande y verde. */
    final CellStyle tileText;
    final CellStyle tileValue;

    XlsxStyles(XSSFWorkbook workbook) {
        this.workbook = workbook;
        this.dataFormat = workbook.createDataFormat();

        this.title = styled(bold(13));
        this.subtitle = styled(italic());
        this.label = styled(bold(10));
        this.text = styled(null);
        this.note = styled(italic());
        this.tileText = styled(colored(9, false, MUTED));
        this.tileValue = styled(colored(18, true, BRAND));

        this.tableHeader = styled(bold(10));
        this.tableHeader.setFillForegroundColor(IndexedColors.GREY_25_PERCENT.getIndex());
        this.tableHeader.setFillPattern(FillPatternType.SOLID_FOREGROUND);
        this.tableHeader.setAlignment(HorizontalAlignment.CENTER);
        this.tableHeader.setVerticalAlignment(VerticalAlignment.CENTER);
        this.tableHeader.setWrapText(true);

        this.integer = numeric("#,##0");
        this.ratio = numeric("0.0%");
        this.date = numeric("dd/mm/yyyy");
    }

    CellStyle decimal(int scale) {
        return decimals.computeIfAbsent(scale,
                key -> numeric(key <= 0 ? "#,##0" : "#,##0." + "0".repeat(key)));
    }

    private CellStyle numeric(String pattern) {
        CellStyle style = styled(null);
        style.setDataFormat(dataFormat.getFormat(pattern));
        style.setAlignment(HorizontalAlignment.RIGHT);
        return style;
    }

    private CellStyle styled(Font font) {
        CellStyle style = workbook.createCellStyle();
        if (font != null) {
            style.setFont(font);
        }
        return style;
    }

    private Font bold(int points) {
        Font font = workbook.createFont();
        font.setBold(true);
        font.setFontHeightInPoints((short) points);
        return font;
    }

    private Font colored(int points, boolean isBold, int rgb) {
        XSSFFont font = workbook.createFont();
        font.setBold(isBold);
        font.setFontHeightInPoints((short) points);
        font.setColor(new XSSFColor(new Color(rgb), null));
        return font;
    }

    private Font italic() {
        Font font = workbook.createFont();
        font.setItalic(true);
        return font;
    }
}
