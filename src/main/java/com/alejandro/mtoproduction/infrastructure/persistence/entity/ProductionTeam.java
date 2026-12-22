package com.alejandro.mtoproduction.infrastructure.persistence.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.Immutable;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Quien construye: la foto de un equipo de construccion de {@code mto-resources}, con su mismo id.
 * Hibernate solo la lee; la escribe el manejador de sus eventos con el upsert nativo de
 * {@code ProductionTeamRepository}. No se audita.
 */
@Entity
@Immutable
@Table(name = "production_team")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ProductionTeam {

    @Id
    @Column(name = "id")
    private UUID id;

    @Column(name = "code")
    private String code;

    @Column(name = "name")
    private String name;

    @Column(name = "active")
    private boolean active;

    @JdbcTypeCode(SqlTypes.ARRAY)
    @Column(name = "execution_package_ids", columnDefinition = "bigint[]")
    private List<Long> executionPackageIds;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "leader", columnDefinition = "jsonb")
    private TeamPerson leader;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "supervisor", columnDefinition = "jsonb")
    private TeamPerson supervisor;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "chief_supervisor", columnDefinition = "jsonb")
    private TeamPerson chiefSupervisor;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "members", columnDefinition = "jsonb")
    private List<TeamPerson> members;

    @JdbcTypeCode(SqlTypes.ARRAY)
    @Column(name = "usernames", columnDefinition = "varchar(100)[]")
    private List<String> usernames;

    @Column(name = "default_vehicle_code")
    private String defaultVehicleCode;

    /** Los vehiculos del equipo; vacio en uno guardado antes de {@code V15} hasta su siguiente evento. */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "vehicles", columnDefinition = "jsonb")
    private List<TeamVehicle> vehicles;

    @Column(name = "source_sequence_number")
    private Long sourceSequenceNumber;

    /** La dotacion que trabaja: el jefe y sus linemen, sin repetir a nadie. */
    public List<TeamPerson> crew() {
        List<TeamPerson> crew = new ArrayList<>();
        if (leader != null) {
            crew.add(leader);
        }
        if (members != null) {
            for (TeamPerson member : members) {
                if (crew.stream().noneMatch(person -> person.personId().equals(member.personId()))) {
                    crew.add(member);
                }
            }
        }
        return crew;
    }

    public List<TeamVehicle> getVehicles() {
        return vehicles == null ? List.of() : vehicles;
    }

    /** Si trabaja en ese paquete. Un equipo sin paquetes trabaja en cualquiera. */
    public boolean worksIn(Long executionPackageId) {
        return executionPackageIds == null || executionPackageIds.isEmpty() || executionPackageIds.contains(executionPackageId);
    }
}
