package com.alejandro.mtoproduction.infrastructure.persistence.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.validation.constraints.NotNull;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.envers.Audited;
import org.hibernate.envers.RelationTargetAuditMode;

import java.time.LocalDate;

/**
 * Lo previsto de una actividad en un paquete de ejecucion: cuando empieza y cuando acaba. El avance previsto
 * a una fecha es lineal entre las dos, y es con lo que se compara el real.
 */
@Entity
@Audited
@Table(name = "activity_target")
@Getter
@Setter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor(access = AccessLevel.PRIVATE)
@Builder
public class ActivityTarget extends VersionedEntity {

    @NotNull
    @Column(name = "execution_package_id", nullable = false, updatable = false)
    private Long executionPackageId;

    @NotNull
    @Audited(targetAuditMode = RelationTargetAuditMode.NOT_AUDITED)
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "activity_id", nullable = false, updatable = false)
    private WorkActivity activity;

    @NotNull
    @Column(name = "planned_start", nullable = false)
    private LocalDate plannedStart;

    @NotNull
    @Column(name = "planned_end", nullable = false)
    private LocalDate plannedEnd;
}
