package com.alejandro.mtoproduction.infrastructure.persistence.entity;

import com.alejandro.mtoproduction.domain.model.WireRunPlanner;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.Immutable;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.math.BigDecimal;
import java.util.UUID;

/**
 * Lo que hay que construir: la foto de un perfil, una mensula, un seccionador o un aislador de
 * {@code mto-configuration}. Hibernate solo la lee: la escriben los manejadores de datos maestros con el
 * upsert nativo de {@code WorkElementRepository}, con la marca de la secuencia dentro de la sentencia. No se
 * audita (Envers no veria ese SQL) y no es un {@code AuditableEntity}.
 *
 * <p>Su clave de negocio es {@code (type, sourceEntityId)}: el id de {@code mto-configuration} se repite
 * entre los cuatro tipos.</p>
 */
@Entity
@Immutable
@Table(name = "work_element")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class WorkElement {

    @Id
    @Column(name = "id")
    private UUID id;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.NAMED_ENUM)
    @Column(name = "type", columnDefinition = "work_element_type")
    private WorkElementType type;

    @Column(name = "source_entity_id")
    private Long sourceEntityId;

    @Column(name = "code")
    private String code;

    @Column(name = "track_id")
    private Long trackId;

    @Column(name = "execution_package_id")
    private Long executionPackageId;

    @Column(name = "station_id")
    private Long stationId;

    @Column(name = "kp", precision = 12, scale = 3)
    private BigDecimal kp;

    @Column(name = "order_in_track")
    private Integer orderInTrack;

    /** El perfil de una mensula, o del poste en el que esta un seccionador. */
    @Column(name = "parent_source_id")
    private Long parentSourceId;

    @Column(name = "has_foundation")
    private boolean hasFoundation;

    @Column(name = "has_anchorage")
    private boolean hasAnchorage;

    @Column(name = "has_portal")
    private boolean hasPortal;

    @Column(name = "foundation_code")
    private String foundationCode;

    @Column(name = "pole_type_code")
    private String poleTypeCode;

    @Column(name = "portal_code")
    private String portalCode;

    /** El tipo de soporte del perfil, como lo publica mto-configuration; nulo si no lo dice. */
    @Column(name = "support_type_code")
    private String supportTypeCode;

    @Column(name = "anchorage_codes")
    private String anchorageCodes;

    @Column(name = "sectioning_codes")
    private String sectioningCodes;

    @Column(name = "profile_status")
    private String profileStatus;

    /**
     * Si es un soporte de catenaria rigida (y, en una mensula, si lo es su apoyo): lo dice el tipo de soporte que
     * publica {@code mto-configuration}. No lleva poste ni mensula que montar.
     */
    @Column(name = "rigid")
    private boolean rigid;

    @Column(name = "enabled")
    private boolean enabled;

    @Column(name = "source_sequence_number")
    private Long sourceSequenceNumber;

    /** Si una actividad con esa aplicabilidad se hace sobre este elemento. */
    public boolean admits(WorkApplicability applicability) {
        return switch (applicability) {
            case ALL -> true;
            case WITH_FOUNDATION -> hasFoundation;
            case WITH_ANCHORAGE -> hasAnchorage;
            case WITH_PORTAL -> hasPortal;
            case WITH_TENSIONING -> WireRunPlanner.isCatenaryTermination(anchorageCodes);
            case CONVENTIONAL -> !rigid;
            case RIGID -> rigid;
        };
    }
}
