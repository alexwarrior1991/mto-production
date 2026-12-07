package com.alejandro.mtoproduction.application.service.impl;

import com.alejandro.mtoproduction.application.dto.activity.ActivityResponse;
import com.alejandro.mtoproduction.application.dto.activity.ActivityUpdateRequest;
import com.alejandro.mtoproduction.application.dto.audit.EntityRevisionResponse;
import com.alejandro.mtoproduction.application.dto.common.MergePatch;
import com.alejandro.mtoproduction.application.dto.common.PageResponse;
import com.alejandro.mtoproduction.application.exception.NotFoundException;
import com.alejandro.mtoproduction.application.exception.StaleVersionException;
import com.alejandro.mtoproduction.application.mapper.AuditableMapper;
import com.alejandro.mtoproduction.application.service.ActivityService;
import com.alejandro.mtoproduction.application.service.EntityAuditService;
import com.alejandro.mtoproduction.infrastructure.persistence.entity.WorkActivity;
import com.alejandro.mtoproduction.infrastructure.persistence.entity.WorkUnit;
import com.alejandro.mtoproduction.infrastructure.persistence.repository.WorkActivityRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Locale;
import java.util.Set;

@Service
@RequiredArgsConstructor
class ActivityServiceImpl implements ActivityService {

    /** Nada de una actividad se vacia: todo lo que cambia es obligatorio. */
    private static final Set<String> CLEARABLE = Set.of();

    private final WorkActivityRepository repository;
    private final AuditableMapper auditableMapper;
    private final EntityAuditService auditService;

    @Override
    @Transactional(readOnly = true)
    public List<ActivityResponse> findAll() {
        return repository.findAllByOrderBySortOrderAscCodeAsc().stream().map(this::toResponse).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public ActivityResponse findByCode(String code) {
        return toResponse(activity(code));
    }

    @Override
    @Transactional
    public ActivityResponse patch(String code, MergePatch<ActivityUpdateRequest> patch) {
        PatchRules.requireClearable(patch, CLEARABLE);
        ActivityUpdateRequest values = patch.values();
        WorkActivity activity = activity(code);
        StaleVersionException.check("Activity " + activity.getCode(), activity.getVersion(), values.version());
        if (values.name() != null) {
            activity.setName(PatchRules.requireText(values.name(), "name"));
        }
        PatchRules.set(patch, "sortOrder", values.sortOrder(), activity::setSortOrder);
        PatchRules.set(patch, "weight", values.weight(), activity::setWeight);
        PatchRules.set(patch, "active", values.active(), activity::setActive);
        return toResponse(repository.saveAndFlush(activity));
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<EntityRevisionResponse<ActivityResponse>> findRevisions(String code, Pageable pageable) {
        return auditService.findRevisions(WorkActivity.class, activity(code).getId(), this::toResponse, pageable);
    }

    private WorkActivity activity(String code) {
        String normalized = code == null ? "" : code.trim().toUpperCase(Locale.ROOT);
        return repository.findByCode(normalized)
                .orElseThrow(() -> new NotFoundException("Activity", "Activity with code %s was not found".formatted(normalized)));
    }

    ActivityResponse toResponse(WorkActivity activity) {
        return new ActivityResponse(activity.getId(), activity.getCode(), activity.getName(), activity.getSortOrder(), activity.getScope(),
                activity.getApplicability(), WorkUnit.of(activity.getScope()), activity.getWeight(), activity.getActive(),
                activity.getVersion(), auditableMapper.toAuditMetadata(activity), activity.getStage(), activity.systems());
    }
}
