package com.alejandro.mtoproduction.infrastructure.persistence.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.ToString;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.envers.Audited;
import org.hibernate.type.SqlTypes;

import java.math.BigDecimal;

/**
 * Una actividad de la obra (hormigonar un macizo, izar un poste, tender el sustentador...). El catalogo lo
 * siembra la migracion en su orden habitual de montaje; por la API solo cambian su nombre, su orden, su peso
 * en el avance total y si esta activa. Su {@code code}, sobre que se mide y a que aplica no cambian nunca:
 * lo ya registrado se mide con ellos.
 */
@Entity
@Audited
@Table(name = "work_activity")
@Getter
@Setter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@ToString(callSuper = true, onlyExplicitlyIncluded = true)
public class WorkActivity extends VersionedEntity {

    @NotBlank
    @Size(max = 40)
    @Column(name = "code", nullable = false, updatable = false, length = 40)
    @ToString.Include
    private String code;

    @NotBlank
    @Size(max = 150)
    @Column(name = "name", nullable = false, length = 150)
    private String name;

    @NotNull
    @Column(name = "sort_order", nullable = false)
    private Integer sortOrder;

    @NotNull
    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.NAMED_ENUM)
    @Column(name = "scope", nullable = false, updatable = false, columnDefinition = "work_scope")
    private WorkScope scope;

    @NotNull
    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.NAMED_ENUM)
    @Column(name = "applicability", nullable = false, updatable = false, columnDefinition = "work_applicability")
    private WorkApplicability applicability;

    /** La fase de la obra: lo que el mapa de produccion pinta con ella. */
    @NotNull
    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.NAMED_ENUM)
    @Column(name = "stage", nullable = false, updatable = false, columnDefinition = "work_stage")
    private WorkStage stage;

    /**
     * A que sistemas de tendido aplica una actividad de canton, separados por comas ({@code FLEXIBLE,TRAMWAY});
     * nulo en las que no se miden sobre un canton. Como el {@code scope}, no cambia nunca.
     */
    @Size(max = 100)
    @Column(name = "wire_systems", updatable = false, length = 100)
    private String wireSystems;

    @NotNull
    @Column(name = "weight", nullable = false, precision = 6, scale = 2)
    private BigDecimal weight;

    @NotNull
    @Column(name = "active", nullable = false)
    private Boolean active;

    /** Los sistemas de tendido a los que aplica, en el orden del enumerado; vacio si no se mide sobre un canton. */
    public java.util.List<WireSystem> systems() {
        if (wireSystems == null || wireSystems.isBlank()) {
            return java.util.List.of();
        }
        java.util.Set<String> names = java.util.Set.of(wireSystems.split("\\s*,\\s*"));
        return java.util.Arrays.stream(WireSystem.values()).filter(system -> names.contains(system.name())).toList();
    }

    /** Si se hace sobre un tramo de ese sistema. */
    public boolean appliesTo(WireSystem system) {
        return scope.isWireRun() && systems().contains(system);
    }
}
