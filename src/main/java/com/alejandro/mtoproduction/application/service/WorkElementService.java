package com.alejandro.mtoproduction.application.service;

import com.alejandro.mtoproduction.application.dto.common.PageResponse;
import com.alejandro.mtoproduction.application.dto.element.WorkElementResponse;
import com.alejandro.mtoproduction.infrastructure.persistence.entity.WorkElementType;
import org.springframework.data.domain.Pageable;

import java.util.UUID;

/** Lo que hay que construir. Solo se lee: lo escriben los datos maestros de {@code mto-configuration}. */
public interface WorkElementService {

    PageResponse<WorkElementResponse> search(String search, WorkElementType type, Long trackId, Long executionPackageId, Boolean enabled,
                                             Pageable pageable);

    WorkElementResponse findById(UUID id);
}
