package com.alejandro.mtoproduction.application.exception;

/**
 * mto-stock no ha respondido: red, tiempo agotado, un 5xx, o la cuenta de servicio sin token o sin permiso
 * (401/403). Reintentar tiene sentido en cuanto vuelva: la linea de material queda {@code FAILED} y el parte
 * sigue adelante. Que stock responda que no es {@link StockRejectedException}.
 */
public class StockUnavailableException extends BusinessException {

    public StockUnavailableException(String message) {
        super(message);
    }

    public StockUnavailableException(String message, Throwable cause) {
        super(message, cause);
    }
}
