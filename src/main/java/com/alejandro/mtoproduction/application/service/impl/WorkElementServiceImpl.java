package com.alejandro.mtoproduction.application.service.impl;

import com.alejandro.mtoproduction.application.dto.common.PageResponse;
import com.alejandro.mtoproduction.application.dto.element.WorkElementResponse;
import com.alejandro.mtoproduction.application.exception.NotFoundException;
import com.alejandro.mtoproduction.application.mapper.PageMapper;
import com.alejandro.mtoproduction.application.service.WorkElementService;
import com.alejandro.mtoproduction.infrastructure.persistence.entity.WorkElement;
import com.alejandro.mtoproduction.infrastructure.persistence.entity.WorkElementType;
import com.alejandro.mtoproduction.infrastructure.persistence.repository.WorkElementRepository;
import com.alejandro.mtoproduction.infrastructure.persistence.specification.WorkElementSpecification;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
@RequiredArgsConstructor
class WorkElementServiceImpl implements WorkElementService {

    private final WorkElementRepository repository;

    @Override
    @Transactional(readOnly = true)
    public PageResponse<WorkElementResponse> search(String search, WorkElementType type, Long trackId, Long executionPackageId,
                                                    Boolean enabled, Pageable pageable) {
        return PageMapper.toPageResponse(
                repository.findAll(WorkElementSpecification.filter(search, type, trackId, executionPackageId, enabled), pageable),
                WorkElementServiceImpl::toResponse);
    }

    @Override
    @Transactional(readOnly = true)
    public WorkElementResponse findById(UUID id) {
        return repository.findById(id).map(WorkElementServiceImpl::toResponse).orElseThrow(() -> new NotFoundException("Work element", id));
    }

    static WorkElementResponse toResponse(WorkElement element) {
        return new WorkElementResponse(element.getId(), element.getType(), element.getSourceEntityId(), element.getCode(),
                element.getTrackId(), element.getExecutionPackageId(), element.getStationId(), element.getKp(), element.getOrderInTrack(),
                element.getParentSourceId(), element.isHasFoundation(), element.isHasAnchorage(), element.isHasPortal(),
                element.getFoundationCode(), element.getPoleTypeCode(), element.getPortalCode(), element.getAnchorageCodes(),
                element.getSectioningCodes(), element.getProfileStatus(), element.isEnabled(), element.isRigid());
    }
}
