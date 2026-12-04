package com.alejandro.mtoproduction.application.exception;

/**
 * Quien escribe figura en algun equipo de construccion y el parte es de otro: el permiso esta, pero queda
 * fuera de su ambito. Responde 403 {@code SCP-403}, como el ambito por paquete de {@code mto-maintenance}.
 */
public class ScopeDeniedException extends BusinessException {

    public ScopeDeniedException(String message) {
        super(message);
    }
}
