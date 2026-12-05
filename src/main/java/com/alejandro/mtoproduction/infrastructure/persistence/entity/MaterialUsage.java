package com.alejandro.mtoproduction.infrastructure.persistence.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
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
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.envers.Audited;
import org.hibernate.type.SqlTypes;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * El material gastado en un parte: un material de un almacen de {@code mto-stock}, por sus ids, con una
 * copia de su codigo, su nombre y su unidad de cuando se apunto. Al enviar el parte es una salida del
 * almacen; {@code stockStatus} dice como fue.
 */
@Entity
@Audited
@Table(name = "material_usage")
@Getter
@Setter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor(access = AccessLevel.PRIVATE)
@Builder
public class MaterialUsage extends VersionedEntity {

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "report_id", nullable = false, updatable = false)
    private DailyReport report;

    @NotNull
    @Column(name = "material_id", nullable = false, updatable = false)
    private UUID materialId;

    @Column(name = "material_code", length = 64)
    private String materialCode;

    @Column(name = "material_name", length = 255)
    private String materialName;

    @Column(name = "unit_of_measure", length = 32)
    private String unitOfMeasure;

    @NotNull
    @Column(name = "warehouse_id", nullable = false, updatable = false)
    private UUID warehouseId;

    @NotNull
    @Column(name = "quantity", nullable = false, precision = 19, scale = 6)
    private BigDecimal quantity;

    @Column(name = "notes", length = 500)
    private String notes;

    @NotNull
    @Builder.Default
    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.NAMED_ENUM)
    @Column(name = "stock_status", nullable = false, columnDefinition = "material_sync_status")
    private MaterialSyncStatus stockStatus = MaterialSyncStatus.PENDING;

    @Column(name = "stock_project_id")
    private UUID stockProjectId;

    @Column(name = "stock_error_code", length = 32)
    private String stockErrorCode;

    @Column(name = "stock_error", length = 1000)
    private String stockError;

    @Column(name = "synced_at")
    private Instant syncedAt;
}
