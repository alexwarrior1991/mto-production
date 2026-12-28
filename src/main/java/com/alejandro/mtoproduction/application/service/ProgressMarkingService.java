package com.alejandro.mtoproduction.application.service;

import com.alejandro.mtoproduction.application.dto.common.PageResponse;
import com.alejandro.mtoproduction.application.dto.marking.MarkingRequest;
import com.alejandro.mtoproduction.application.dto.marking.MarkingResponse;
import com.alejandro.mtoproduction.application.dto.marking.MarkingResultResponse;
import com.alejandro.mtoproduction.application.dto.marking.MarkingStatusResponse;
import org.springframework.data.domain.Pageable;

import java.util.List;
import java.util.UUID;

/**
 * El avance puesto a mano, sin parte diario: lo que ya estaba hecho en una linea antes de esta aplicacion. Cuenta en
 * el avance, el mapa y la tira de una via, y no en el rendimiento de ningun equipo; no gasta material ni publica
 * hitos. Lo que se hace desde ahora entra por los partes.
 */
public interface ProgressMarkingService {

    /** Como esta cada actividad en unas vias de un paquete, o en todas sin ninguna. */
    MarkingStatusResponse status(Long executionPackageId, List<Long> trackIds);

    /** Marca lo que falta de lo pedido. Lo que ya esta en un parte, aunque sea un borrador, no se toca. */
    MarkingResultResponse mark(MarkingRequest request);

    /** Desmarca, de los elementos y los cantones que se digan, lo puesto a mano. Lo de un parte se cambia en su parte. */
    MarkingResultResponse clear(MarkingRequest request);

    /** Lo marcado, lo mas reciente primero; de un paquete, o de todos sin el. */
    PageResponse<MarkingResponse> findAll(Long executionPackageId, Pageable pageable);

    /** Deshace una marca entera; 409 si ya lo estaba. */
    MarkingResponse undo(UUID id);
}
