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
import org.hibernate.envers.NotAudited;
import org.hibernate.envers.RelationTargetAuditMode;

import java.math.BigDecimal;
import java.util.UUID;

/**
 * Una linea de avance: una actividad hecha sobre un elemento (cantidad 1) o unos metros de una actividad sobre un
 * canton. Uno de los dos, nunca los dos. Es de un parte o, si se puso a mano, de una marca.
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

    /** El parte que la registro; nulo en una puesta a mano, que tiene su {@link #markingId}. Uno de los dos. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "report_id", updatable = false)
    private DailyReport report;

    /**
     * La marca a mano de la que es ({@code progress_marking}): avance de antes de la aplicacion, sin parte. Estas
     * lineas solo las escribe y las quita {@code ProgressMarkingRepository}, con SQL nativo: Envers no las ve y su
     * rastro es su marca.
     */
    @NotAudited
    @Column(name = "marking_id", insertable = false, updatable = false)
    private UUID markingId;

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
