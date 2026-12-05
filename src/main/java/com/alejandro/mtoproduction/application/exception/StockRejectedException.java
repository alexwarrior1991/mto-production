package com.alejandro.mtoproduction.application.exception;

/**
 * mto-stock ha respondido y ha dicho que no: sin existencias (409 {@code STK-001}), un material, un almacen
 * o un proyecto que no existe o esta retirado. Repetir la misma llamada daria lo mismo: la linea de material
 * queda {@code REJECTED} con el motivo. Lleva el codigo de stock tal como llego.
 */
public class StockRejectedException extends BusinessException {

    private final int status;
    private final String stockErrorCode;

    public StockRejectedException(String message, int status, String stockErrorCode, Throwable cause) {
        super(message, cause);
        this.status = status;
        this.stockErrorCode = stockErrorCode;
    }

    public int getStatus() {
        return status;
    }

    /** {@code STK-001}, {@code MAT-404}..., o null si la respuesta no lo traia. */
    public String getStockErrorCode() {
        return stockErrorCode;
    }
}
