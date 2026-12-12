package com.alejandro.mtoproduction.application.exception;

/**
 * mto-stock no ha respondido porque ni se le ha llamado: el circuito {@code stock} esta abierto. A diferencia
 * de cualquier otra {@link StockUnavailableException}, lo pedido seguro que no viajo: la linea no queda en duda.
 */
public class StockNotCalledException extends StockUnavailableException {

    public StockNotCalledException(String message, Throwable cause) {
        super(message, cause);
    }
}
