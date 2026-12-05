package com.alejandro.mtoproduction.application.exception;

/**
 * Regla del avance incumplida: el elemento ya tiene hecha esa actividad en otro parte, o los metros de un
 * canton pasan de su longitud. Responde 409 {@code PRG-001}.
 */
public class ProgressRuleException extends BusinessException {

    public ProgressRuleException(String message) {
        super(message);
    }
}
