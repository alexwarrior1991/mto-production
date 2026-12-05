package com.alejandro.mtoproduction.application.service;

import com.alejandro.mtoproduction.application.dto.target.TargetRequest;
import com.alejandro.mtoproduction.application.dto.target.TargetResponse;

import java.util.List;

/** Lo previsto: el inicio y el fin de cada actividad en cada paquete. */
public interface TargetService {

    /** Todos, o los de un paquete. */
    List<TargetResponse> findAll(Long executionPackageId);

    /** Crea o sustituye el de esa actividad en ese paquete. */
    TargetResponse put(Long executionPackageId, String activityCode, TargetRequest request);

    void delete(Long executionPackageId, String activityCode);
}
