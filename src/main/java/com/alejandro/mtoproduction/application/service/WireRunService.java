package com.alejandro.mtoproduction.application.service;

import com.alejandro.mtoproduction.infrastructure.persistence.entity.WireSystem;
import com.alejandro.mtoproduction.application.dto.audit.EntityRevisionResponse;
import com.alejandro.mtoproduction.application.dto.common.MergePatch;
import com.alejandro.mtoproduction.application.dto.common.PageResponse;
import com.alejandro.mtoproduction.application.dto.wirerun.WireRunProposal;
import com.alejandro.mtoproduction.application.dto.wirerun.WireRunRequest;
import com.alejandro.mtoproduction.application.dto.wirerun.WireRunResponse;
import com.alejandro.mtoproduction.application.dto.wirerun.WireRunUpdateRequest;
import org.springframework.data.domain.Pageable;

import java.util.List;
import java.util.UUID;

/** Los cantones: el tramo de hilo entre dos anclajes de una via. */
public interface WireRunService {

    WireRunResponse create(WireRunRequest request);

    WireRunResponse patch(UUID id, MergePatch<WireRunUpdateRequest> patch);

    WireRunResponse findById(UUID id);

    PageResponse<WireRunResponse> search(String search, Long trackId, Boolean enabled, Pageable pageable);

    void delete(UUID id);

    /**
     * Los cantones que saldrian de los anclajes de una via. No guarda nada.
     *
     * @param anchorageCode si viene, solo cuentan los perfiles cuyos codigos de anclaje lo contienen
     * @param system        el sistema de lo propuesto que no es de catenaria rigida (la rigida la dicen sus soportes):
     *                      sin codigo de anclaje, flexible (por defecto) o tranviaria; con el, cualquiera
     */
    List<WireRunProposal> propose(Long trackId, String anchorageCode, WireSystem system);

    default List<WireRunProposal> propose(Long trackId, String anchorageCode) {
        return propose(trackId, anchorageCode, null);
    }

    PageResponse<EntityRevisionResponse<WireRunResponse>> findRevisions(UUID id, Pageable pageable);
}
