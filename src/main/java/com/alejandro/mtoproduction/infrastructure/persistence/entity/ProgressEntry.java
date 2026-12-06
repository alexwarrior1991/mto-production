package com.alejandro.mtoproduction.infrastructure.persistence.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.envers.Audited;
import org.hibernate.envers.RelationTargetAuditMode;

import java.math.BigDecimal;

/**
 * Una linea de avance de un parte: una actividad hecha sobre un elemento (cantidad 1) o unos metros de una
 * actividad sobre un canton. Uno de los dos, nunca los dos.
 *
 * <p>La actividad, el elemento y el canton se leen tal como son ahora ({@code NOT_AUDITED}): el elemento es
 * una foto de {@code mto-configuration} sin revisiones, y lo que cuenta la historia de la linea es que se
 * registro, no como se llamaba entonces la actividad.</p>
 */
@Entity
@Audited
@Table(name = "progress_entry")
@Getter
@Setter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor(access = AccessLevel.PRIVATE)
@Builder
public class ProgressEntry extends VersionedEntity {

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "report_id", nullable = false, updatable = false)
    private DailyReport report;

    @NotNull
    @Audited(targetAuditMode = RelationTargetAuditMode.NOT_AUDITED)
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "activity_id", nullable = false, updatable = false)
    private WorkActivity activity;

    @Audited(targetAuditMode = RelationTargetAuditMode.NOT_AUDITED)
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "element_id", updatable = false)
    private WorkElement element;

    @Audited(targetAuditMode = RelationTargetAuditMode.NOT_AUDITED)
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "wire_run_id", updatable = false)
    private WireRun wireRun;

    /** 1 sobre un elemento; los metros de ese dia sobre un canton. */
    @NotNull
    @Column(name = "quantity", nullable = false, precision = 12, scale = 3)
    private BigDecimal quantity;

    /** Entre que KP se tendio, si se dijo: solo sobre un canton, y los dos o ninguno. */
    @Column(name = "from_kp", precision = 12, scale = 3)
    private BigDecimal fromKp;

    @Column(name = "to_kp", precision = 12, scale = 3)
    private BigDecimal toKp;

    @Size(max = 500)
    @Column(name = "notes", length = 500)
    private String notes;
}
