package com.alejandro.mtoproduction.application.service;

import com.alejandro.mtoproduction.application.dto.activity.ActivityResponse;
import com.alejandro.mtoproduction.application.dto.activity.ActivityUpdateRequest;
import com.alejandro.mtoproduction.application.dto.audit.EntityRevisionResponse;
import com.alejandro.mtoproduction.application.dto.common.MergePatch;
import com.alejandro.mtoproduction.application.dto.common.PageResponse;
import org.springframework.data.domain.Pageable;

import java.util.List;

/** El catalogo de actividades. Una actividad se nombra por su codigo, que no cambia. */
public interface ActivityService {

    /** Todas, en su orden. */
    List<ActivityResponse> findAll();

    ActivityResponse findByCode(String code);

    ActivityResponse patch(String code, MergePatch<ActivityUpdateRequest> patch);

    PageResponse<EntityRevisionResponse<ActivityResponse>> findRevisions(String code, Pageable pageable);
}
