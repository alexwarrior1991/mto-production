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

import java.util.UUID;

/**
 * Un vehiculo con el que se trabajo en un parte. Es una copia de como era ese dia: su codigo y su nombre se
 * guardan aqui, y cambiar el equipo o la flota despues no reescribe el parte.
 */
@Entity
@Audited
@Table(name = "daily_report_vehicle")
@Getter
@Setter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor(access = AccessLevel.PRIVATE)
@Builder
public class DailyReportVehicle extends VersionedEntity {

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "report_id", nullable = false, updatable = false)
    private DailyReport report;

    /** El vehiculo, id de {@code mto-resources}. */
    @NotNull
    @Column(name = "vehicle_id", nullable = false, updatable = false)
    private UUID vehicleId;

    @Column(name = "vehicle_code", length = 32)
    private String vehicleCode;

    @Column(name = "vehicle_name", length = 150)
    private String vehicleName;
}
