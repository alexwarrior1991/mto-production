package com.alejandro.mtoproduction.application.service.impl;

import com.alejandro.mtoproduction.infrastructure.persistence.entity.WorkElement;
import com.alejandro.mtoproduction.application.dto.audit.EntityRevisionResponse;
import com.alejandro.mtoproduction.application.dto.common.MergePatch;
import com.alejandro.mtoproduction.application.dto.common.PageResponse;
import com.alejandro.mtoproduction.application.dto.wirerun.WireRunProposal;
import com.alejandro.mtoproduction.application.dto.wirerun.WireRunRequest;
import com.alejandro.mtoproduction.application.dto.wirerun.WireRunResponse;
import com.alejandro.mtoproduction.application.dto.wirerun.WireRunUpdateRequest;
import com.alejandro.mtoproduction.application.dto.wirerun.WireRunsFromProposalsRequest;
import com.alejandro.mtoproduction.application.dto.wirerun.WireRunsFromProposalsResponse;
import com.alejandro.mtoproduction.application.exception.DuplicateCodeException;
import com.alejandro.mtoproduction.application.exception.NotFoundException;
import com.alejandro.mtoproduction.application.exception.ProgressRuleException;
import com.alejandro.mtoproduction.application.exception.StaleVersionException;
import com.alejandro.mtoproduction.application.exception.ValidationException;
import com.alejandro.mtoproduction.application.mapper.AuditableMapper;
import com.alejandro.mtoproduction.application.mapper.PageMapper;
import com.alejandro.mtoproduction.application.service.EntityAuditService;
import com.alejandro.mtoproduction.application.service.WireRunService;
import com.alejandro.mtoproduction.domain.model.WireRunPlanner;
import com.alejandro.mtoproduction.infrastructure.persistence.entity.WireRun;
import com.alejandro.mtoproduction.infrastructure.persistence.entity.WireSystem;
import com.alejandro.mtoproduction.infrastructure.persistence.entity.WorkElementType;
import com.alejandro.mtoproduction.infrastructure.persistence.repository.ProgressEntryRepository;
import com.alejandro.mtoproduction.infrastructure.persistence.repository.WireRunRepository;
import com.alejandro.mtoproduction.infrastructure.persistence.repository.WorkElementRepository;
import com.alejandro.mtoproduction.infrastructure.persistence.specification.WireRunSpecification;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Service
@RequiredArgsConstructor
class WireRunServiceImpl implements WireRunService {

    private static final Set<String> CLEARABLE = Set.of("notes");

    private final WireRunRepository repository;
    private final WorkElementRepository elementRepository;
    private final ProgressEntryRepository entryRepository;
    private final AuditableMapper auditableMapper;
    private final EntityAuditService auditService;

    @Override
    @Transactional
    public WireRunResponse create(WireRunRequest request) {
        String code = PatchRules.requireText(request.code(), "code").toUpperCase(Locale.ROOT);
        if (repository.existsByTrackIdAndCodeIgnoreCase(request.trackId(), code)) {
            throw new DuplicateCodeException("Wire run", code);
        }
        WireRun run = WireRun.builder()
                .code(code)
                .trackId(request.trackId())
                .startKp(request.startKp())
                .endKp(request.endKp())
                .lengthM(request.lengthM() != null ? request.lengthM() : request.endKp().subtract(request.startKp()))
                .notes(normalize(request.notes()))
                .system(request.system() == null ? WireSystem.FLEXIBLE : request.system())
                .build();
        requireConsistent(run);
        return toResponse(repository.saveAndFlush(run));
    }

    @Override
    @Transactional
    public WireRunResponse patch(UUID id, MergePatch<WireRunUpdateRequest> patch) {
        PatchRules.requireClearable(patch, CLEARABLE);
        WireRunUpdateRequest values = patch.values();
        // Con su fila bloqueada, como quien registra metros sobre el: su longitud no baja de lo ya registrado.
        WireRun run = repository.findByIdForUpdate(id).orElseThrow(() -> new NotFoundException("Wire run", id));
        StaleVersionException.check("Wire run " + run.getCode(), run.getVersion(), values.version());
        if (values.code() != null) {
            String code = PatchRules.requireText(values.code(), "code").toUpperCase(Locale.ROOT);
            if (!code.equalsIgnoreCase(run.getCode()) && repository.existsByTrackIdAndCodeIgnoreCase(run.getTrackId(), code)) {
                throw new DuplicateCodeException("Wire run", code);
            }
            run.setCode(code);
        }
        PatchRules.set(patch, "startKp", values.startKp(), run::setStartKp);
        PatchRules.set(patch, "endKp", values.endKp(), run::setEndKp);
        PatchRules.set(patch, "lengthM", values.lengthM(), run::setLengthM);
        PatchRules.set(patch, "notes", normalize(values.notes()), run::setNotes);
        PatchRules.set(patch, "enabled", values.enabled(), run::setEnabled);
        if (values.system() != null && values.system() != run.getSystem()) {
            // Lo registrado se midio con las actividades de su sistema: con otro, dejaria de contar.
            if (entryRepository.existsOnWireRun(run.getId())) {
                throw new ProgressRuleException("Wire run %s has progress recorded on it as %s: its system cannot change".formatted(run.getCode(),
                        run.getSystem()));
            }
            run.setSystem(values.system());
        }
        requireConsistent(run);
        BigDecimal recorded = entryRepository.maxRecordedOnWireRun(run.getId());
        if (run.getLengthM() != null && recorded.compareTo(run.getLengthM()) > 0) {
            throw new ProgressRuleException("Wire run %s has %s m recorded: its length cannot be %s m".formatted(run.getCode(),
                    recorded.stripTrailingZeros().toPlainString(), run.getLengthM().stripTrailingZeros().toPlainString()));
        }
        return toResponse(repository.saveAndFlush(run));
    }

    @Override
    @Transactional(readOnly = true)
    public WireRunResponse findById(UUID id) {
        return toResponse(run(id));
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<WireRunResponse> search(String search, Long trackId, Boolean enabled, Pageable pageable) {
        Map<Long, Long> packages = new HashMap<>();
        return PageMapper.toPageResponse(repository.findAll(WireRunSpecification.filter(search, trackId, enabled), pageable),
                run -> toResponse(run, packages.computeIfAbsent(run.getTrackId(), this::packageOf)));
    }

    @Override
    @Transactional
    public void delete(UUID id) {
        WireRun run = run(id);
        if (entryRepository.existsOnWireRun(id)) {
            throw new ProgressRuleException("Wire run %s has progress recorded on it and cannot be deleted: disable it instead"
                    .formatted(run.getCode()));
        }
        repository.delete(run);
    }

    @Override
    @Transactional(readOnly = true)
    public List<WireRunProposal> propose(Long trackId, String anchorageCode, WireSystem system) {
        String wanted = anchorageCode == null || anchorageCode.isBlank() ? null : anchorageCode.trim().toLowerCase(Locale.ROOT);
        WireSystem others = system == null ? WireSystem.FLEXIBLE : system;
        List<WorkElement> profiles = elementRepository.findEnabledOfTrack(trackId, WorkElementType.PROFILE);
        List<WireRunPlanner.PlannedRun> planned;
        if (wanted != null) {
            // Con un codigo, los perfiles que lo llevan (AnFW, por ejemplo, para los tramos de feeder), de punta a
            // punta de la via y del sistema que se diga.
            planned = WireRunPlanner.plan(profiles.stream()
                    .filter(profile -> profile.getAnchorageCodes() != null && profile.getAnchorageCodes().toLowerCase(Locale.ROOT).contains(wanted))
                    .map(profile -> new WireRunPlanner.AnchorPoint(profile.getCode(), profile.getKp()))
                    .toList());
        } else {
            if (others != WireSystem.FLEXIBLE && others != WireSystem.TRAMWAY) {
                throw new ValidationException("Without an anchorage code the proposal is of the catenary: system must be FLEXIBLE or TRAMWAY");
            }
            // Sin codigo, la catenaria: los tramos de rigida, de solape a solape; los demas, entre sus anclajes de
            // sustentador e hilo de contacto. Un perfil que no dice su tipo de soporte es del sistema del anterior.
            planned = WireRunPlanner.planTrack(profiles.stream()
                    .map(profile -> new WireRunPlanner.Support(profile.getCode(), profile.getKp(),
                            profile.isRigid() ? Boolean.TRUE : profile.getSupportTypeCode() == null ? null : Boolean.FALSE,
                            WireRunPlanner.isCatenaryTermination(profile.getAnchorageCodes()),
                            WireRunPlanner.isOverlap(profile.getSectioningCodes())))
                    .toList());
        }
        List<WireRun> existing = repository.findByTrackIdOrderByStartKpAscIdAsc(trackId);
        return planned.stream()
                .map(run -> {
                    WireSystem own = run.rigid() ? WireSystem.RIGID : others;
                    return new WireRunProposal(run.code(), trackId, run.startKp(), run.endKp(), run.lengthM(), run.startProfile(),
                            run.endProfile(),
                            // Ya existe el de esos kp y ese sistema: un feeder puede ir entre los mismos que su catenaria.
                            existing.stream().anyMatch(saved -> saved.getStartKp().compareTo(run.startKp()) == 0
                                    && saved.getEndKp().compareTo(run.endKp()) == 0 && saved.getSystem() == own),
                            run.warning(), own);
                })
                .toList();
    }

    @Override
    @Transactional
    public WireRunsFromProposalsResponse createFromProposals(WireRunsFromProposalsRequest request) {
        List<WireRunResponse> created = new ArrayList<>();
        List<WireRunProposal> toReview = new ArrayList<>();
        List<Long> skipped = new ArrayList<>();
        for (Long trackId : request.trackIds().stream().distinct().toList()) {
            boolean hasCatenary = repository.findByTrackIdOrderByStartKpAscIdAsc(trackId).stream()
                    .anyMatch(run -> Boolean.TRUE.equals(run.getEnabled()) && run.getSystem().isCatenary());
            List<WireRunProposal> proposals = hasCatenary ? List.of() : propose(trackId, null, request.system());
            if (proposals.isEmpty()) {
                skipped.add(trackId);
                continue;
            }
            for (WireRunProposal proposal : proposals) {
                if (proposal.warning() != null || proposal.exists() || repository.existsByTrackIdAndCodeIgnoreCase(trackId, proposal.code())) {
                    toReview.add(proposal);
                } else {
                    created.add(create(new WireRunRequest(proposal.code(), trackId, proposal.startKp(), proposal.endKp(), proposal.lengthM(), null,
                            proposal.system())));
                }
            }
        }
        return new WireRunsFromProposalsResponse(created, toReview, skipped);
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<EntityRevisionResponse<WireRunResponse>> findRevisions(UUID id, Pageable pageable) {
        return auditService.findRevisions(WireRun.class, id, this::toResponse, pageable);
    }

    private WireRun run(UUID id) {
        return repository.findById(id).orElseThrow(() -> new NotFoundException("Wire run", id));
    }

    private Long packageOf(Long trackId) {
        return elementRepository.findExecutionPackageOfTrack(trackId).orElse(null);
    }

    private WireRunResponse toResponse(WireRun run) {
        return toResponse(run, packageOf(run.getTrackId()));
    }

    private WireRunResponse toResponse(WireRun run, Long executionPackageId) {
        return new WireRunResponse(run.getId(), run.getCode(), run.getTrackId(), executionPackageId, run.getStartKp(), run.getEndKp(),
                run.getLengthM(), run.getNotes(), run.getEnabled(), run.getVersion(), auditableMapper.toAuditMetadata(run), run.getSystem());
    }

    /** El kp final no es anterior al inicial, y un canton mide algo. */
    private static void requireConsistent(WireRun run) {
        if (run.getEndKp().compareTo(run.getStartKp()) < 0) {
            throw new ValidationException("endKp cannot be before startKp");
        }
        if (run.getLengthM() == null || run.getLengthM().signum() <= 0) {
            throw new ValidationException("lengthM must be greater than zero: say it, or give two different kp");
        }
    }

    private static String normalize(String text) {
        return text == null || text.isBlank() ? null : text.trim();
    }
}
