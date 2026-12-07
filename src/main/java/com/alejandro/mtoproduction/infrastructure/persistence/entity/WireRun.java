package com.alejandro.mtoproduction.infrastructure.persistence.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import org.hibernate.type.SqlTypes;
import org.hibernate.annotations.JdbcTypeCode;
import jakarta.persistence.Enumerated;
import jakarta.persistence.EnumType;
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
import org.hibernate.envers.Audited;

import java.math.BigDecimal;

/**
 * Un canton: el tramo de hilo entre dos anclajes de una via. Sobre el se miden, en metros y con parciales,
 * el tendido, el pendolado, la regulacion y la verificacion. Es de este servicio: {@code mto-configuration}
 * no lo tiene.
 */
@Entity
@Audited
@Table(name = "wire_run")
@Getter
@Setter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor(access = AccessLevel.PRIVATE)
@Builder
@ToString(callSuper = true, onlyExplicitlyIncluded = true)
public class WireRun extends VersionedEntity {

    @NotBlank
    @Size(max = 40)
    @Column(name = "code", nullable = false, length = 40)
    @ToString.Include
    private String code;

    /** La via, id de {@code mto-configuration}. No cambia: un canton de otra via es otro canton. */
    @NotNull
    @Column(name = "track_id", nullable = false, updatable = false)
    private Long trackId;

    @NotNull
    @Column(name = "start_kp", nullable = false, precision = 12, scale = 3)
    private BigDecimal startKp;

    @NotNull
    @Column(name = "end_kp", nullable = false, precision = 12, scale = 3)
    private BigDecimal endKp;

    @NotNull
    @Column(name = "length_m", nullable = false, precision = 12, scale = 3)
    private BigDecimal lengthM;

    /** Lo que se tiende en el: de ello depende que actividades le aplican. */
    @NotNull
    @Builder.Default
    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.NAMED_ENUM)
    @Column(name = "system", nullable = false, columnDefinition = "wire_system")
    private WireSystem system = WireSystem.FLEXIBLE;

    @Size(max = 500)
    @Column(name = "notes", length = 500)
    private String notes;

    @NotNull
    @Builder.Default
    @Column(name = "enabled", nullable = false)
    private Boolean enabled = true;
}
