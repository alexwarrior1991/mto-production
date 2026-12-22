package com.alejandro.mtoproduction.infrastructure.persistence.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.Immutable;

import java.util.UUID;

/**
 * Con que se construye: la foto minima de un vehiculo de la flota de {@code mto-resources}, con su mismo id.
 * Hibernate solo la lee; la escribe el manejador de sus eventos con el upsert nativo de
 * {@code FleetVehicleRepository}. No se audita. Su movilidad y su estado son valores de {@code mto-resources}:
 * texto, no enumerados de aqui.
 */
@Entity
@Immutable
@Table(name = "fleet_vehicle")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class FleetVehicle {

    @Id
    @Column(name = "id")
    private UUID id;

    @Column(name = "code")
    private String code;

    @Column(name = "name")
    private String name;

    @Column(name = "type_code")
    private String typeCode;

    @Column(name = "type_name")
    private String typeName;

    @Column(name = "mobility")
    private String mobility;

    @Column(name = "active")
    private boolean active;

    @Column(name = "available")
    private Boolean available;

    @Column(name = "operational_status")
    private String operationalStatus;

    @Column(name = "source_sequence_number")
    private Long sourceSequenceNumber;
}
