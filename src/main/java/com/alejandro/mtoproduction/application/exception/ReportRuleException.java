package com.alejandro.mtoproduction.application.exception;

/**
 * Regla de un parte diario incumplida: el estado no admite el cambio (enviar uno enviado, tocar uno
 * aprobado), ya hay un parte de ese equipo, fecha y turno, o el equipo no esta activo. Responde 409
 * {@code RPT-001}.
 */
public class ReportRuleException extends BusinessException {

    public ReportRuleException(String message) {
        super(message);
    }
}
