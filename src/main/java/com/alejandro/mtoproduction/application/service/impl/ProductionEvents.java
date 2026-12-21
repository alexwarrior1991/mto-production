package com.alejandro.mtoproduction.application.service.impl;

import com.alejandro.mtoproduction.application.dto.messaging.DomainEvent;
import com.alejandro.mtoproduction.infrastructure.persistence.entity.DailyReport;
import com.alejandro.mtoproduction.infrastructure.persistence.entity.DailyReportVehicle;
import com.alejandro.mtoproduction.infrastructure.persistence.entity.ProductionTeam;
import com.alejandro.mtoproduction.infrastructure.persistence.entity.TeamPerson;
import com.alejandro.mtoproduction.infrastructure.persistence.entity.WorkActivity;
import com.alejandro.mtoproduction.infrastructure.persistence.entity.WorkUnit;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * El contrato de los eventos propios: sus nombres y lo que lleva cada uno en {@code values}, construidos en
 * un solo sitio. Lo consume {@code mto-notification}, que copia los ejemplos de
 * {@code docs/messaging/examples} como fixtures; {@code MessagingContractExamplesTest} construye cada
 * ejemplo con esta clase y la factoria real y lo compara con el fichero.
 *
 * <p><strong>Las claves solo se anaden.</strong> Renombrar o quitar una, o un nombre de entidad o de evento,
 * rompe a los consumidores. Ningun {@code values} lleva secretos: {@link DomainEvent} rechaza la clave que
 * huela a credencial.</p>
 *
 * <p>Dos entidades. {@code daily-report} cuenta lo que le pasa a un parte ({@code submitted},
 * {@code approved}, {@code rejected}), con las mismas claves en los tres. {@code milestone} cuenta que una
 * actividad ha llegado al 100 % en una via o en un paquete ({@code reached}), una sola vez.</p>
 */
public final class ProductionEvents {

    public static final String DAILY_REPORT = "daily-report";
    public static final String MILESTONE = "milestone";

    public static final String SUBMITTED = "submitted";
    public static final String APPROVED = "approved";
    public static final String REJECTED = "rejected";
    public static final String REACHED = "reached";

    /** El ambito de un hito: una via o un paquete entero. */
    public static final String SCOPE_TRACK = "TRACK";
    public static final String SCOPE_PACKAGE = "PACKAGE";

    private ProductionEvents() {
    }

    /**
     * Lo que le paso a un parte. {@code leader} es el jefe del equipo tal como es ahora, que es a quien avisa
     * un rechazo; {@code entries}, {@code people} y {@code personHours}, lo que tenia el parte en ese momento, y
     * {@code vehicles}, con que vehiculos se trabajo ({@code [{vehicleId, code, name}]}, por codigo; vacia sin ninguno).
     */
    public static DomainEvent dailyReport(DailyReport report, long entries, long people, BigDecimal personHours,
                                          List<DailyReportVehicle> vehicles, String eventName) {
        ProductionTeam team = report.getTeam();
        Map<String, Object> values = new LinkedHashMap<>();
        values.put("code", report.getCode());
        values.put("reportDate", report.getReportDate().toString());
        values.put("shift", report.getShift().name());
        values.put("status", report.getStatus().name());
        values.put("executionPackageId", report.getExecutionPackageId());
        Map<String, Object> teamRef = new LinkedHashMap<>();
        teamRef.put("id", team.getId().toString());
        teamRef.put("code", team.getCode());
        teamRef.put("name", team.getName());
        values.put("team", teamRef);
        values.put("leader", personRef(team.getLeader()));
        values.put("entries", entries);
        values.put("people", people);
        values.put("personHours", personHours);
        values.put("incidents", report.getIncidents());
        values.put("submittedBy", report.getSubmittedBy());
        values.put("approvedBy", report.getApprovedBy());
        values.put("rejectedBy", report.getRejectedBy());
        values.put("rejectionReason", report.getRejectionReason());
        List<Map<String, Object>> vehicleRefs = new ArrayList<>();
        for (DailyReportVehicle vehicle : vehicles) {
            Map<String, Object> ref = new LinkedHashMap<>();
            ref.put("vehicleId", vehicle.getVehicleId().toString());
            ref.put("code", vehicle.getVehicleCode());
            ref.put("name", vehicle.getVehicleName());
            vehicleRefs.add(ref);
        }
        values.put("vehicles", vehicleRefs);
        return new DomainEvent(DAILY_REPORT, report.getId().toString(), eventName, values);
    }

    /**
     * Una actividad terminada en una via o en un paquete. El id del evento es el del hito
     * ({@code <scope>-<id>-<activityCode>}), que es unico: se publica una vez.
     *
     * @param scope       {@link #SCOPE_TRACK} o {@link #SCOPE_PACKAGE}
     * @param trackId     la via, o nulo en un hito de paquete
     * @param report      el parte que lo cerro
     */
    public static DomainEvent milestone(String scope, Long trackId, Long executionPackageId, WorkActivity activity, BigDecimal total,
                                        DailyReport report) {
        Map<String, Object> values = new LinkedHashMap<>();
        values.put("scope", scope);
        values.put("trackId", trackId);
        values.put("executionPackageId", executionPackageId);
        Map<String, Object> activityRef = new LinkedHashMap<>();
        activityRef.put("code", activity.getCode());
        activityRef.put("name", activity.getName());
        activityRef.put("unit", WorkUnit.of(activity.getScope()).name());
        values.put("activity", activityRef);
        values.put("total", total);
        values.put("reportId", report.getId().toString());
        values.put("reportCode", report.getCode());
        values.put("reportDate", report.getReportDate().toString());
        long scopeId = SCOPE_TRACK.equals(scope) ? trackId : executionPackageId;
        return new DomainEvent(MILESTONE, milestoneId(scope, scopeId, activity.getCode()), REACHED, values);
    }

    public static String milestoneId(String scope, long scopeId, String activityCode) {
        return scope.toLowerCase(java.util.Locale.ROOT) + "-" + scopeId + "-" + activityCode;
    }

    private static Map<String, Object> personRef(TeamPerson person) {
        if (person == null) {
            return null;
        }
        Map<String, Object> ref = new LinkedHashMap<>();
        ref.put("personId", person.personId().toString());
        ref.put("code", person.code());
        ref.put("fullName", person.fullName());
        ref.put("username", person.username());
        return ref;
    }
}
