package com.alejandro.mtoproduction.infrastructure.persistence.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.ToString;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.envers.Audited;
import org.hibernate.envers.RelationTargetAuditMode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.time.LocalDate;

/**
 * El parte diario: lo que hizo un equipo de construccion en una fecha y un turno, en un paquete de
 * ejecucion. Sus personas ({@link DailyReportPerson}) y sus lineas de avance ({@link ProgressEntry}) cuelgan
 * de el. Un parte por equipo, fecha y turno.
 *
 * <p>El equipo es una foto de {@code mto-resources} que solo escribe el SQL nativo, asi que no tiene
 * revisiones: se lee tal como es ahora ({@code NOT_AUDITED}), tambien en el historial.</p>
 */
@Entity
@Audited
@Table(name = "daily_report")
@Getter
@Setter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor(access = AccessLevel.PRIVATE)
@Builder
@ToString(callSuper = true, onlyExplicitlyIncluded = true)
public class DailyReport extends VersionedEntity {

    @NotBlank
    @Size(max = 16)
    @Column(name = "code", nullable = false, updatable = false, length = 16)
    @ToString.Include
    private String code;

    @NotNull
    @Column(name = "report_date", nullable = false)
    private LocalDate reportDate;

    @NotNull
    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.NAMED_ENUM)
    @Column(name = "shift", nullable = false, columnDefinition = "work_shift")
    private WorkShift shift;

    @NotNull
    @Audited(targetAuditMode = RelationTargetAuditMode.NOT_AUDITED)
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "team_id", nullable = false, updatable = false)
    private ProductionTeam team;

    /** El paquete de ejecucion, id de {@code mto-configuration}: todo lo que registra el parte es de el. */
    @NotNull
    @Column(name = "execution_package_id", nullable = false, updatable = false)
    private Long executionPackageId;

    @NotNull
    @Builder.Default
    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.NAMED_ENUM)
    @Column(name = "status", nullable = false, columnDefinition = "daily_report_status")
    private DailyReportStatus status = DailyReportStatus.DRAFT;

    @Column(name = "notes", columnDefinition = "text")
    private String notes;

    /** Lo que paro o retraso el trabajo ese dia. */
    @Column(name = "incidents", columnDefinition = "text")
    private String incidents;

    @Column(name = "submitted_at")
    private Instant submittedAt;

    @Size(max = 100)
    @Column(name = "submitted_by", length = 100)
    private String submittedBy;

    @Column(name = "approved_at")
    private Instant approvedAt;

    @Size(max = 100)
    @Column(name = "approved_by", length = 100)
    private String approvedBy;

    @Column(name = "rejected_at")
    private Instant rejectedAt;

    @Size(max = 100)
    @Column(name = "rejected_by", length = 100)
    private String rejectedBy;

    @Size(max = 500)
    @Column(name = "rejection_reason", length = 500)
    private String rejectionReason;
}
