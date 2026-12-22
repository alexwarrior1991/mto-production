package com.alejandro.mtoproduction.infrastructure.persistence.repository;

import com.alejandro.mtoproduction.infrastructure.persistence.entity.FleetVehicle;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.UUID;

/**
 * La flota. Se lee con JPA y solo se escribe aqui, con SQL nativo y la marca de la secuencia del outbox de
 * {@code mto-resources} dentro de la sentencia, como los equipos.
 */
public interface FleetVehicleRepository extends JpaRepository<FleetVehicle, UUID> {

    List<FleetVehicle> findAllByOrderByCodeAscIdAsc();

    /**
     * Lo que dice el evento, si no es anterior a lo guardado.
     *
     * @return 1 si escribio, 0 si el evento era anterior a lo guardado
     */
    @Modifying
    @Query(value = """
            insert into fleet_vehicle (
                id, code, name, type_code, type_name, mobility, active, available, operational_status, source_sequence_number
            ) values (
                :id, :code, :name, :typeCode, :typeName, :mobility, :active, cast(:available as boolean), :operationalStatus, :sequenceNumber
            ) on conflict (id) do update
               set code = excluded.code,
                   name = excluded.name,
                   type_code = excluded.type_code,
                   type_name = excluded.type_name,
                   mobility = excluded.mobility,
                   active = excluded.active,
                   available = excluded.available,
                   operational_status = excluded.operational_status,
                   source_sequence_number = coalesce(excluded.source_sequence_number, fleet_vehicle.source_sequence_number),
                   updated_at = now()
             where fleet_vehicle.source_sequence_number is null
                or excluded.source_sequence_number is null
                or excluded.source_sequence_number >= fleet_vehicle.source_sequence_number
            """, nativeQuery = true)
    int upsertFromResources(
            @Param("id") UUID id,
            @Param("code") String code,
            @Param("name") String name,
            @Param("typeCode") String typeCode,
            @Param("typeName") String typeName,
            @Param("mobility") String mobility,
            @Param("active") boolean active,
            @Param("available") Boolean available,
            @Param("operationalStatus") String operationalStatus,
            @Param("sequenceNumber") Long sequenceNumber
    );

    /**
     * Una baja cuyo evento no trae lo que hace falta para guardarlo: desactiva el que ya se conocia y avanza la marca.
     *
     * @return 1 si escribio, 0 si no se conocia o el evento era anterior a lo guardado
     */
    @Modifying
    @Query(value = """
            update fleet_vehicle
               set active = false,
                   available = false,
                   source_sequence_number = coalesce(cast(:sequenceNumber as bigint), source_sequence_number),
                   updated_at = now()
             where id = :id
               and (source_sequence_number is null
                    or cast(:sequenceNumber as bigint) is null
                    or cast(:sequenceNumber as bigint) >= source_sequence_number)
            """, nativeQuery = true)
    int deactivateFromResources(@Param("id") UUID id, @Param("sequenceNumber") Long sequenceNumber);
}
