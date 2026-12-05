package com.alejandro.mtoproduction.application.service;

import com.alejandro.mtoproduction.application.dto.progress.ProgressSummaryResponse;
import com.alejandro.mtoproduction.application.dto.progress.TeamPerformanceResponse;
import com.alejandro.mtoproduction.application.dto.progress.TrackMapResponse;
import com.alejandro.mtoproduction.application.dto.progress.TrackProgressResponse;
import com.alejandro.mtoproduction.application.dto.progress.TrackProgressSummaryResponse;

import java.time.LocalDate;
import java.util.List;

/** El avance de la obra. No se guarda: se calcula cada vez, de los partes enviados y aprobados. */
public interface ProgressService {

    /** Por actividad, con lo previsto a hoy; de un paquete, o de toda la obra sin el. */
    ProgressSummaryResponse summary(Long executionPackageId);

    /** Por via. */
    List<TrackProgressSummaryResponse> byTrack(Long executionPackageId);

    /** Por via, solo las que pasan por una estacion (las que tienen en ella algun perfil); sin estacion, todas. */
    List<TrackProgressSummaryResponse> byTrack(Long executionPackageId, Long stationId);

    /** La tira de una via: cada elemento con el estado de cada actividad, y sus cantones. */
    TrackProgressResponse track(Long trackId);

    /** El mapa de produccion de una via: sus postes por fases, sus vanos, sus equipos y sus cantones, ya calculado. */
    TrackMapResponse map(Long trackId);

    /** Lo que rindio cada equipo en cada actividad entre dos fechas, incluidas. */
    List<TeamPerformanceResponse> byTeam(Long executionPackageId, LocalDate from, LocalDate to);
}
