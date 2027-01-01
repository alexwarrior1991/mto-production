package com.alejandro.mtoproduction.application.dto.export;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * El valor de una celda con el tipo con el que hay que escribirlo, para que en el .xlsx las fechas sean fechas y los
 * numeros, numeros: con cadenas ya formateadas no se podria ordenar, filtrar ni sumar.
 *
 * <p>Es sellada a proposito: los exportadores la recorren con un {@code switch} sin {@code default}, asi que un tipo nuevo
 * no compila hasta que alguien decide como se pinta.</p>
 */
public sealed interface ReportValue {

    ReportValue EMPTY = new Empty();

    record Empty() implements ReportValue {
    }

    record Text(String value) implements ReportValue {
    }

    record Count(long value) implements ReportValue {
    }

    /** @param scale los decimales con los que se lee */
    record Decimal(BigDecimal value, int scale) implements ReportValue {
    }

    /** De 0 a 1, y se pinta como porcentaje: el formato de Excel ya multiplica por cien. */
    record Ratio(BigDecimal value) implements ReportValue {
    }

    record Date(LocalDate value) implements ReportValue {
    }

    /** Una cadena en blanco es ausencia de dato, no un texto vacio: en la hoja son celdas distintas. */
    static ReportValue text(String value) {
        return value == null || value.isBlank() ? EMPTY : new Text(value.trim());
    }

    static ReportValue count(long value) {
        return new Count(value);
    }

    static ReportValue decimal(BigDecimal value, int scale) {
        return value == null ? EMPTY : new Decimal(value, scale);
    }

    static ReportValue ratio(BigDecimal value) {
        return value == null ? EMPTY : new Ratio(value);
    }

    static ReportValue date(LocalDate value) {
        return value == null ? EMPTY : new Date(value);
    }
}
