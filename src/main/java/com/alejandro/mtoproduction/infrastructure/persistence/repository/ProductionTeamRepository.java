package com.alejandro.mtoproduction.infrastructure.persistence.repository;

import com.alejandro.mtoproduction.infrastructure.persistence.entity.ProductionTeam;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.UUID;

/**
 * Los equipos de construccion. Se leen con JPA y solo se escriben aqui, con SQL nativo y la marca de la
 * secuencia del outbox de {@code mto-resources} dentro de la sentencia.
 */
public interface ProductionTeamRepository extends JpaRepository<ProductionTeam, UUID> {

    List<ProductionTeam> findAllByOrderByCodeAsc();

    /** Los equipos activos, por codigo: de su dotacion sale quien puede figurar en un parte. */
    List<ProductionTeam> findAllByActiveTrueOrderByCodeAsc();

    /** Los equipos activos en los que figura esa persona: el ambito de quien escribe. */
    @Query(value = "select * from production_team where active and cast(:username as varchar) = any (usernames) order by code",
            nativeQuery = true)
    List<ProductionTeam> findActiveByUsername(@Param("username") String username);

    /**
     * Lo que dice el evento, si no es anterior a lo guardado. Los paquetes viajan como un literal de array
     * ({@code {4,5}}), las personas y los vehiculos como JSON y los nombres de usuario como otro literal de array.
     *
     * @return 1 si escribio, 0 si el evento era anterior a lo guardado
     */
    @Modifying
    @Query(value = """
            insert into production_team (
                id, code, name, active, execution_package_ids, leader, supervisor, chief_supervisor, members, usernames,
                default_vehicle_code, vehicles, source_sequence_number
            ) values (
                :id, :code, :name, :active, cast(:executionPackageIds as bigint[]), cast(:leader as jsonb),
                cast(:supervisor as jsonb), cast(:chiefSupervisor as jsonb), cast(:members as jsonb),
                cast(:usernames as varchar(100)[]), :defaultVehicleCode, cast(:vehicles as jsonb), :sequenceNumber
            ) on conflict (id) do update
               set code = excluded.code,
                   name = excluded.name,
                   active = excluded.active,
                   execution_package_ids = excluded.execution_package_ids,
                   leader = excluded.leader,
                   supervisor = excluded.supervisor,
                   chief_supervisor = excluded.chief_supervisor,
                   members = excluded.members,
                   usernames = excluded.usernames,
                   default_vehicle_code = excluded.default_vehicle_code,
                   vehicles = excluded.vehicles,
                   source_sequence_number = coalesce(excluded.source_sequence_number, production_team.source_sequence_number),
                   updated_at = now()
             where production_team.source_sequence_number is null
                or excluded.source_sequence_number is null
                or excluded.source_sequence_number >= production_team.source_sequence_number
            """, nativeQuery = true)
    int upsertFromResources(
            @Param("id") UUID id,
            @Param("code") String code,
            @Param("name") String name,
            @Param("active") boolean active,
            @Param("executionPackageIds") String executionPackageIds,
            @Param("leader") String leader,
            @Param("supervisor") String supervisor,
            @Param("chiefSupervisor") String chiefSupervisor,
            @Param("members") String members,
            @Param("usernames") String usernames,
            @Param("defaultVehicleCode") String defaultVehicleCode,
            @Param("vehicles") String vehicles,
            @Param("sequenceNumber") Long sequenceNumber
    );

    /**
     * Un equipo que deja de ser de construccion, o cuyo evento no trae lo que hace falta para guardarlo:
     * desactiva el que ya se conocia y avanza la marca.
     *
     * @return 1 si escribio, 0 si no se conocia o el evento era anterior a lo guardado
     */
    @Modifying
    @Query(value = """
            update production_team
               set active = false,
                   source_sequence_number = coalesce(cast(:sequenceNumber as bigint), source_sequence_number),
                   updated_at = now()
             where id = :id
               and (source_sequence_number is null
                    or cast(:sequenceNumber as bigint) is null
                    or cast(:sequenceNumber as bigint) >= source_sequence_number)
            """, nativeQuery = true)
    int deactivateFromResources(@Param("id") UUID id, @Param("sequenceNumber") Long sequenceNumber);
}
