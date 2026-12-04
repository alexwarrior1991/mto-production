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
import org.hibernate.envers.Audited;

import java.math.BigDecimal;
import java.util.UUID;

/**
 * Una persona que trabajo en un parte y cuantas horas. Es una copia de quien era en el equipo ese dia: su
 * nombre y su usuario se guardan aqui, y cambiar el equipo despues no reescribe el parte.
 */
@Entity
@Audited
@Table(name = "daily_report_person")
@Getter
@Setter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor(access = AccessLevel.PRIVATE)
@Builder
public class DailyReportPerson extends VersionedEntity {

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "report_id", nullable = false, updatable = false)
    private DailyReport report;

    /** La persona, id de {@code mto-resources}. */
    @NotNull
    @Column(name = "person_id", nullable = false, updatable = false)
    private UUID personId;

    @Column(name = "person_code", length = 32)
    private String personCode;

    @Column(name = "full_name", length = 260)
    private String fullName;

    @Column(name = "username", length = 100)
    private String username;

    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(name = "role", nullable = false, length = 20)
    private ReportPersonRole role;

    @NotNull
    @Column(name = "hours", nullable = false, precision = 4, scale = 2)
    private BigDecimal hours;
}
