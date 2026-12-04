package com.alejandro.mtoproduction.application.service.impl;

import com.alejandro.mtoproduction.application.dto.target.TargetRequest;
import com.alejandro.mtoproduction.application.dto.target.TargetResponse;
import com.alejandro.mtoproduction.application.exception.NotFoundException;
import com.alejandro.mtoproduction.application.exception.StaleVersionException;
import com.alejandro.mtoproduction.application.exception.ValidationException;
import com.alejandro.mtoproduction.application.mapper.AuditableMapper;
import com.alejandro.mtoproduction.application.service.TargetService;
import com.alejandro.mtoproduction.infrastructure.persistence.entity.ActivityTarget;
import com.alejandro.mtoproduction.infrastructure.persistence.entity.WorkActivity;
import com.alejandro.mtoproduction.infrastructure.persistence.repository.ActivityTargetRepository;
import com.alejandro.mtoproduction.infrastructure.persistence.repository.WorkActivityRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Locale;
import java.util.Optional;

@Service
@RequiredArgsConstructor
class TargetServiceImpl implements TargetService {

    private final ActivityTargetRepository repository;
    private final WorkActivityRepository activityRepository;
    private final AuditableMapper auditableMapper;

    @Override
    @Transactional(readOnly = true)
    public List<TargetResponse> findAll(Long executionPackageId) {
        return repository.findAllWithActivity().stream()
                .filter(target -> executionPackageId == null || executionPackageId.equals(target.getExecutionPackageId()))
                .map(this::toResponse)
                .toList();
    }

    @Override
    @Transactional
    public TargetResponse put(Long executionPackageId, String activityCode, TargetRequest request) {
        if (request.plannedEnd().isBefore(request.plannedStart())) {
            throw new ValidationException("plannedEnd cannot be before plannedStart");
        }
        WorkActivity activity = activity(activityCode);
        Optional<ActivityTarget> existing = repository.findOne(executionPackageId, activity.getId());
        ActivityTarget target;
        if (existing.isPresent()) {
            target = existing.get();
            StaleVersionException.check("Target of %s in package %d".formatted(activity.getCode(), executionPackageId), target.getVersion(),
                    request.version());
            target.setPlannedStart(request.plannedStart());
            target.setPlannedEnd(request.plannedEnd());
        } else {
            target = ActivityTarget.builder()
                    .executionPackageId(executionPackageId)
                    .activity(activity)
                    .plannedStart(request.plannedStart())
                    .plannedEnd(request.plannedEnd())
                    .build();
        }
        return toResponse(repository.saveAndFlush(target));
    }

    @Override
    @Transactional
    public void delete(Long executionPackageId, String activityCode) {
        WorkActivity activity = activity(activityCode);
        repository.delete(repository.findOne(executionPackageId, activity.getId())
                .orElseThrow(() -> new NotFoundException("Activity target",
                        "Activity %s has no target in execution package %d".formatted(activity.getCode(), executionPackageId))));
    }

    private WorkActivity activity(String code) {
        String normalized = code == null ? "" : code.trim().toUpperCase(Locale.ROOT);
        return activityRepository.findByCode(normalized)
                .orElseThrow(() -> new NotFoundException("Activity", "Activity with code %s was not found".formatted(normalized)));
    }

    private TargetResponse toResponse(ActivityTarget target) {
        return new TargetResponse(target.getId(), target.getExecutionPackageId(), target.getActivity().getCode(),
                target.getActivity().getName(), target.getPlannedStart(), target.getPlannedEnd(), target.getVersion(),
                auditableMapper.toAuditMetadata(target));
    }
}
