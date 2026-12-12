package com.alejandro.mtoproduction.application.exception;

/**
 * mto-stock no ha respondido porque la peticion ni salio de este proceso: el circuito {@code stock} esta abierto,
 * Keycloak no dio el token, o no hubo conexion con mto-stock (rechazada, sin abrirse en su plazo, un host que no
 * se resuelve). A diferencia de cualquier otra {@link StockUnavailableException} (un plazo de lectura, una
 * conexion cortada, un 5xx), lo pedido seguro que no viajo: la linea no queda en duda.
 */
public class StockNotCalledException extends StockUnavailableException {

    public StockNotCalledException(String message, Throwable cause) {
        super(message, cause);
    }
}
