package com.alejandro.mtoproduction.application.service.impl;

import com.alejandro.mtoproduction.application.dto.audit.EntityRevisionResponse;
import com.alejandro.mtoproduction.application.dto.common.MergePatch;
import com.alejandro.mtoproduction.application.dto.common.PageResponse;
import com.alejandro.mtoproduction.application.dto.report.DailyReportRequest;
import com.alejandro.mtoproduction.application.dto.report.DailyReportResponse;
import com.alejandro.mtoproduction.application.dto.report.DailyReportSummaryResponse;
import com.alejandro.mtoproduction.application.dto.report.DailyReportUpdateRequest;
import com.alejandro.mtoproduction.application.dto.report.ProgressEntriesRequest;
import com.alejandro.mtoproduction.application.dto.report.ProgressEntryResponse;
import com.alejandro.mtoproduction.application.dto.report.ReportPeopleRequest;
import com.alejandro.mtoproduction.application.dto.report.ReportPersonRequest;
import com.alejandro.mtoproduction.application.dto.report.ReportPersonResponse;
import com.alejandro.mtoproduction.application.dto.report.ReportVehicleResponse;
import com.alejandro.mtoproduction.application.dto.report.ReportVehiclesRequest;
import com.alejandro.mtoproduction.application.exception.NotFoundException;
import com.alejandro.mtoproduction.application.exception.ProgressRuleException;
import com.alejandro.mtoproduction.application.exception.ReportRuleException;
import com.alejandro.mtoproduction.application.exception.StaleVersionException;
import com.alejandro.mtoproduction.application.exception.ValidationException;
import com.alejandro.mtoproduction.application.mapper.AuditableMapper;
import com.alejandro.mtoproduction.application.mapper.PageMapper;
import com.alejandro.mtoproduction.application.service.DailyReportService;
import com.alejandro.mtoproduction.application.service.DomainEventPublisher;
import com.alejandro.mtoproduction.application.service.EntityAuditService;
import com.alejandro.mtoproduction.configuration.AuditActorResolver;
import com.alejandro.mtoproduction.domain.model.ReportRules;
import com.alejandro.mtoproduction.infrastructure.persistence.entity.DailyReport;
import com.alejandro.mtoproduction.infrastructure.persistence.entity.DailyReportPerson;
import com.alejandro.mtoproduction.infrastructure.persistence.entity.DailyReportStatus;
import com.alejandro.mtoproduction.infrastructure.persistence.entity.DailyReportVehicle;
import com.alejandro.mtoproduction.infrastructure.persistence.entity.FleetVehicle;
import com.alejandro.mtoproduction.infrastructure.persistence.entity.ProductionTeam;
import com.alejandro.mtoproduction.infrastructure.persistence.entity.ProgressEntry;
import com.alejandro.mtoproduction.infrastructure.persistence.entity.ReportPersonRole;
import com.alejandro.mtoproduction.infrastructure.persistence.entity.TeamPerson;
import com.alejandro.mtoproduction.infrastructure.persistence.entity.TeamVehicle;
import com.alejandro.mtoproduction.infrastructure.persistence.entity.WireRun;
import com.alejandro.mtoproduction.infrastructure.persistence.entity.WorkActivity;
import com.alejandro.mtoproduction.infrastructure.persistence.entity.WorkElement;
import com.alejandro.mtoproduction.infrastructure.persistence.entity.WorkShift;
import com.alejandro.mtoproduction.infrastructure.persistence.entity.WorkUnit;
import com.alejandro.mtoproduction.infrastructure.persistence.repository.DailyReportPersonRepository;
import com.alejandro.mtoproduction.infrastructure.persistence.repository.DailyReportRepository;
import com.alejandro.mtoproduction.infrastructure.persistence.repository.DailyReportVehicleRepository;
import com.alejandro.mtoproduction.infrastructure.persistence.repository.FleetVehicleRepository;
import com.alejandro.mtoproduction.infrastructure.persistence.repository.ProductionTeamRepository;
import com.alejandro.mtoproduction.infrastructure.persistence.entity.MaterialUsage;
import com.alejandro.mtoproduction.infrastructure.persistence.repository.MaterialUsageRepository;
import com.alejandro.mtoproduction.infrastructure.persistence.repository.ProgressEntryRepository;
import com.alejandro.mtoproduction.infrastructure.persistence.repository.ProgressQueryRepository;
import com.alejandro.mtoproduction.infrastructure.persistence.repository.WireRunRepository;
import com.alejandro.mtoproduction.infrastructure.persistence.repository.WorkActivityRepository;
import com.alejandro.mtoproduction.infrastructure.persistence.repository.WorkElementRepository;
import com.alejandro.mtoproduction.infrastructure.persistence.specification.DailyReportSpecification;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Los partes diarios. Toda escritura sobre un parte empieza por su fila bloqueada
 * ({@code findByIdForUpdate}): enviar y anadir una linea a la vez van una detras de otra, y la segunda ve lo
 * que dejo la primera.
 *
 * <p>Lo que decide la base y no este codigo: un parte por equipo, fecha y turno, y un elemento una vez por
 * actividad. Aqui se comprueba antes para decir el motivo; el indice unico es la garantia cuando dos lo
 * intentan a la vez.</p>
 */
@Service
@RequiredArgsConstructor
class DailyReportServiceImpl implements DailyReportService {

    /** Las horas con las que nace cada persona de un parte: una jornada. */
    static final BigDecimal DEFAULT_HOURS = new BigDecimal("8");

    private static final Set<String> CLEARABLE = Set.of("notes", "incidents");

    private final DailyReportRepository repository;
    private final DailyReportPersonRepository personRepository;
    private final DailyReportVehicleRepository vehicleRepository;
    private final FleetVehicleRepository fleetRepository;
    private final ProgressEntryRepository entryRepository;
    private final MaterialUsageRepository materialRepository;
    private final ProductionTeamRepository teamRepository;
    private final WorkActivityRepository activityRepository;
    private final WorkElementRepository elementRepository;
    private final WireRunRepository wireRunRepository;
    private final ProgressQueryRepository progressRepository;
    private final ProductionScope scope;
    private final MilestoneRecorder milestones;
    private final DomainEventPublisher events;
    private final AuditableMapper auditableMapper;
    private final EntityAuditService auditService;
    private final Clock clock;
    private final EntityManager entityManager;
    private final IdempotentRequests idempotency;

    @Override
    @Transactional
    public DailyReportResponse create(DailyReportRequest request) {
        return create(request, null);
    }

    @Override
    @Transactional
    public DailyReportResponse create(DailyReportRequest request, String idempotencyKey) {
        // Lo primero: si esta clave ya creo un parte, es ese, tal como esta ahora, y no se vuelve a comprobar nada.
        Optional<List<UUID>> before = idempotency.claim(IdempotentRequests.CREATE_REPORT, idempotencyKey, request);
        if (before.isPresent()) {
            UUID created = before.get().getFirst();
            return toResponse(repository.findById(created).orElseThrow(() -> new NotFoundException("Daily report", created)));
        }
        ProductionTeam team = teamRepository.findById(request.teamId()).orElseThrow(() -> new NotFoundException("Team", request.teamId()));
        if (!team.isActive()) {
            throw new ReportRuleException("Team %s is not active: it cannot have a new daily report".formatted(team.getCode()));
        }
        if (!team.worksIn(request.executionPackageId())) {
            throw new ValidationException("Team %s does not work in execution package %d".formatted(team.getCode(),
                    request.executionPackageId()));
        }
        scope.requireCanWrite(team);
        requireFree(team, request.reportDate(), request.shift(), null);

        DailyReport report = repository.saveAndFlush(DailyReport.builder()
                .code("PR-%06d".formatted(repository.nextCodeNumber()))
                .reportDate(request.reportDate())
                .shift(request.shift())
                .team(team)
                .executionPackageId(request.executionPackageId())
                .notes(normalize(request.notes()))
                .incidents(normalize(request.incidents()))
                .build());
        // La dotacion del equipo tal como es hoy: una copia, que luego se ajusta.
        for (TeamPerson person : team.crew()) {
            personRepository.save(person(report, team, person, DEFAULT_HOURS));
        }
        personRepository.flush();
        // Y sus vehiculos, con el nombre que tengan en la flota (si su evento ya llego).
        Map<UUID, FleetVehicle> fleet = fleetRepository.findAllById(team.getVehicles().stream().map(TeamVehicle::id).toList()).stream()
                .collect(Collectors.toMap(FleetVehicle::getId, Function.identity()));
        for (TeamVehicle vehicle : team.getVehicles()) {
            FleetVehicle known = fleet.get(vehicle.id());
            vehicleRepository.save(DailyReportVehicle.builder()
                    .report(report)
                    .vehicleId(vehicle.id())
                    .vehicleCode(known != null ? known.getCode() : vehicle.code())
                    .vehicleName(known != null ? known.getName() : null)
                    .build());
        }
        vehicleRepository.flush();
        idempotency.complete(IdempotentRequests.CREATE_REPORT, idempotencyKey, List.of(report.getId()));
        return toResponse(report);
    }

    @Override
    @Transactional
    public DailyReportResponse patch(UUID id, MergePatch<DailyReportUpdateRequest> patch) {
        PatchRules.requireClearable(patch, CLEARABLE);
        DailyReportUpdateRequest values = patch.values();
        DailyReport report = editable(id);
        StaleVersionException.check("Daily report " + report.getCode(), report.getVersion(), values.version());

        LocalDate date = values.reportDate() != null ? values.reportDate() : report.getReportDate();
        WorkShift shift = values.shift() != null ? values.shift() : report.getShift();
        if (!date.equals(report.getReportDate()) || shift != report.getShift()) {
            requireFree(report.getTeam(), date, shift, report.getId());
            report.setReportDate(date);
            report.setShift(shift);
        }
        PatchRules.set(patch, "notes", normalize(values.notes()), report::setNotes);
        PatchRules.set(patch, "incidents", normalize(values.incidents()), report::setIncidents);
        return toResponse(repository.saveAndFlush(report));
    }

    @Override
    @Transactional
    public void delete(UUID id) {
        DailyReport report = editable(id);
        // Un parte rechazado vuelve a borrador con su material ya fuera del almacen: ese no se borra, ni el que
        // tiene una salida sin respuesta. Sus lineas se borran una a una, para que quede su revision.
        List<MaterialUsage> materials = materialRepository.findByReport(id);
        materials.forEach(usage -> MaterialUsageServiceImpl.requireRemovable(report, usage));
        materialRepository.deleteAll(materials);
        entryRepository.deleteAll(entryRepository.findByReport(id));
        personRepository.deleteAll(personRepository.findByReport(id));
        vehicleRepository.deleteAll(vehicleRepository.findByReport(id));
        repository.delete(report);
    }

    @Override
    @Transactional(readOnly = true)
    public DailyReportResponse findById(UUID id) {
        return toResponse(repository.findById(id).orElseThrow(() -> new NotFoundException("Daily report", id)));
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<DailyReportSummaryResponse> search(String search, UUID teamId, Long executionPackageId, DailyReportStatus status,
                                                           WorkShift shift, LocalDate from, LocalDate to, Pageable pageable) {
        Page<DailyReport> page = repository.findAll(
                DailyReportSpecification.filter(search, teamId, executionPackageId, status, shift, from, to), pageable);
        Map<UUID, ProgressQueryRepository.ReportCounts> counts = progressRepository
                .countByReports(page.getContent().stream().map(DailyReport::getId).toList()).stream()
                .collect(Collectors.toMap(ProgressQueryRepository.ReportCounts::reportId, Function.identity()));
        return PageMapper.toPageResponse(page, report -> {
            ProgressQueryRepository.ReportCounts count = counts.get(report.getId());
            ProductionTeam team = report.getTeam();
            return new DailyReportSummaryResponse(report.getId(), report.getCode(), report.getReportDate(), report.getShift(),
                    report.getStatus(), team.getId(), team.getCode(), team.getName(), report.getExecutionPackageId(),
                    count == null ? 0 : count.entries(), count == null ? 0 : count.people(),
                    count == null ? BigDecimal.ZERO : count.personHours(), report.getVersion());
        });
    }

    @Override
    @Transactional
    public DailyReportResponse replacePeople(UUID id, ReportPeopleRequest request) {
        DailyReport report = editable(id);
        Set<UUID> wanted = new HashSet<>();
        for (ReportPersonRequest person : request.people()) {
            if (!wanted.add(person.personId())) {
                throw new ValidationException("Person %s is twice in the list".formatted(person.personId()));
            }
        }
        // A quien se conoce: a todo el que figura en algun equipo de construccion activo. Quien ya estaba en el
        // parte se queda aunque su equipo se haya dado de baja: es una copia de aquel dia.
        Map<UUID, TeamPerson> known = new HashMap<>();
        for (ProductionTeam team : teamRepository.findAllByActiveTrueOrderByCodeAsc()) {
            for (TeamPerson person : team.crew()) {
                known.putIfAbsent(person.personId(), person);
            }
        }
        Map<UUID, DailyReportPerson> current = personRepository.findByReport(id).stream()
                .collect(Collectors.toMap(DailyReportPerson::getPersonId, Function.identity()));
        for (ReportPersonRequest wantedPerson : request.people()) {
            DailyReportPerson existing = current.remove(wantedPerson.personId());
            if (existing != null) {
                existing.setHours(wantedPerson.hours());
                continue;
            }
            TeamPerson person = known.get(wantedPerson.personId());
            if (person == null) {
                throw new ValidationException("Person %s is of no active construction team: only they can be in a daily report"
                        .formatted(wantedPerson.personId()));
            }
            personRepository.save(person(report, report.getTeam(), person, wantedPerson.hours()));
        }
        personRepository.deleteAll(current.values());
        personRepository.flush();
        return toResponse(touch(report));
    }

    @Override
    @Transactional
    public DailyReportResponse replaceVehicles(UUID id, ReportVehiclesRequest request) {
        DailyReport report = editable(id);
        Set<UUID> wanted = new HashSet<>();
        for (UUID vehicleId : request.vehicleIds()) {
            if (!wanted.add(vehicleId)) {
                throw new ValidationException("Vehicle %s is twice in the list".formatted(vehicleId));
            }
        }
        Map<UUID, DailyReportVehicle> current = vehicleRepository.findByReport(id).stream()
                .collect(Collectors.toMap(DailyReportVehicle::getVehicleId, Function.identity()));
        // El que ya estaba se queda como era ese dia; el nuevo tiene que ser un vehiculo activo de la flota, sea
        // o no del equipo: uno prestado tambien trabaja.
        Map<UUID, FleetVehicle> fleet = fleetRepository.findAllById(wanted.stream().filter(vehicleId -> !current.containsKey(vehicleId)).toList())
                .stream().collect(Collectors.toMap(FleetVehicle::getId, Function.identity()));
        for (UUID vehicleId : request.vehicleIds()) {
            if (current.remove(vehicleId) != null) {
                continue;
            }
            FleetVehicle vehicle = fleet.get(vehicleId);
            if (vehicle == null) {
                throw new ValidationException("Vehicle %s is not of the fleet: only its vehicles can be in a daily report".formatted(vehicleId));
            }
            if (!vehicle.isActive()) {
                throw new ValidationException("Vehicle %s is not active: it cannot be added to a daily report".formatted(vehicle.getCode()));
            }
            vehicleRepository.save(DailyReportVehicle.builder()
                    .report(report)
                    .vehicleId(vehicle.getId())
                    .vehicleCode(vehicle.getCode())
                    .vehicleName(vehicle.getName())
                    .build());
        }
        vehicleRepository.deleteAll(current.values());
        vehicleRepository.flush();
        return toResponse(touch(report));
    }

    @Override
    @Transactional
    public List<ProgressEntryResponse> addEntries(UUID id, ProgressEntriesRequest request) {
        return addEntries(id, request, null);
    }

    @Override
    @Transactional
    public List<ProgressEntryResponse> addEntries(UUID id, ProgressEntriesRequest request, String idempotencyKey) {
        // Lo primero, antes de bloquear el parte: un reintento no exige que siga en borrador, devuelve lo que hizo.
        Optional<List<UUID>> before = idempotency.claim(IdempotentRequests.ADD_ENTRIES, idempotencyKey, id, request);
        if (before.isPresent()) {
            // Las que sigan en el parte, en el orden en que se crearon; el aviso de orden fue de la primera respuesta.
            Map<UUID, ProgressEntry> stored = entryRepository.findAllById(before.get()).stream()
                    .collect(Collectors.toMap(ProgressEntry::getId, Function.identity()));
            return before.get().stream().map(stored::get).filter(Objects::nonNull).map(entry -> toResponse(entry, null)).toList();
        }
        DailyReport report = editable(id);
        String code = request.activityCode().trim().toUpperCase(Locale.ROOT);
        WorkActivity activity = activityRepository.findByCode(code)
                .orElseThrow(() -> new NotFoundException("Activity", "Activity with code %s was not found".formatted(code)));
        if (!Boolean.TRUE.equals(activity.getActive())) {
            throw new ValidationException("Activity %s is not active: nothing is recorded on it".formatted(activity.getCode()));
        }
        if (!activity.getScope().isWireRun() && (request.fromKp() != null || request.toKp() != null)) {
            throw new ValidationException("A stretch (fromKp, toKp) is only said on a wire run, and %s is measured on elements"
                    .formatted(activity.getCode()));
        }
        List<ProgressEntryResponse> recorded = activity.getScope().isWireRun()
                ? List.of(recordOnWireRun(report, activity, request))
                : recordOnElements(report, activity, request);
        touch(report);
        idempotency.complete(IdempotentRequests.ADD_ENTRIES, idempotencyKey, recorded.stream().map(ProgressEntryResponse::id).toList());
        return recorded;
    }

    @Override
    @Transactional
    public void deleteEntry(UUID id, UUID entryId) {
        DailyReport report = editable(id);
        ProgressEntry entry = entryRepository.findById(entryId)
                .filter(candidate -> candidate.getReport() != null && candidate.getReport().getId().equals(id))
                .orElseThrow(() -> new NotFoundException("Progress entry", entryId));
        entryRepository.delete(entry);
        entryRepository.flush();
        touch(report);
    }

    @Override
    @Transactional
    public DailyReportResponse submit(UUID id) {
        DailyReport report = locked(id);
        scope.requireCanWrite(report.getTeam());
        List<ProgressEntry> entries = entryRepository.findByReport(id);
        ReportRules.submitViolation(report.getStatus().name(), entries.size(), report.getIncidents()).ifPresent(reason -> {
            throw new ReportRuleException("Daily report %s: %s".formatted(report.getCode(), reason));
        });
        report.setStatus(DailyReportStatus.SUBMITTED);
        report.setSubmittedAt(clock.instant());
        report.setSubmittedBy(AuditActorResolver.currentActor());
        report.setRejectedAt(null);
        report.setRejectedBy(null);
        report.setRejectionReason(null);
        // Antes de mirar los hitos: lo que registra este parte ya cuenta desde ahora.
        repository.saveAndFlush(report);
        publish(report, ProductionEvents.SUBMITTED);
        milestones.record(report, entries);
        return toResponse(report);
    }

    @Override
    @Transactional
    public DailyReportResponse approve(UUID id) {
        DailyReport report = locked(id);
        ReportRules.approveViolation(report.getStatus().name()).ifPresent(reason -> {
            throw new ReportRuleException("Daily report %s: %s".formatted(report.getCode(), reason));
        });
        report.setStatus(DailyReportStatus.APPROVED);
        report.setApprovedAt(clock.instant());
        report.setApprovedBy(AuditActorResolver.currentActor());
        repository.saveAndFlush(report);
        publish(report, ProductionEvents.APPROVED);
        return toResponse(report);
    }

    @Override
    @Transactional
    public DailyReportResponse reject(UUID id, String reason) {
        DailyReport report = locked(id);
        ReportRules.rejectViolation(report.getStatus().name()).ifPresent(violation -> {
            throw new ReportRuleException("Daily report %s: %s".formatted(report.getCode(), violation));
        });
        report.setStatus(DailyReportStatus.DRAFT);
        report.setRejectedAt(clock.instant());
        report.setRejectedBy(AuditActorResolver.currentActor());
        report.setRejectionReason(PatchRules.requireText(reason, "reason"));
        report.setSubmittedAt(null);
        report.setSubmittedBy(null);
        repository.saveAndFlush(report);
        publish(report, ProductionEvents.REJECTED);
        return toResponse(report);
    }

    /** Cada revision es la cabecera del parte en ese momento; sus personas, sus vehiculos y sus lineas tienen su propio rastro. */
    @Override
    @Transactional(readOnly = true)
    public PageResponse<EntityRevisionResponse<DailyReportResponse>> findRevisions(UUID id, Pageable pageable) {
        return auditService.findRevisions(DailyReport.class, id, report -> toResponse(report, List.of(), List.of(), List.of()), pageable);
    }

    // ------------------------------------------------------------------------------------------------

    /** Una actividad que se mide en unidades, sobre cada elemento de la lista. */
    private List<ProgressEntryResponse> recordOnElements(DailyReport report, WorkActivity activity, ProgressEntriesRequest request) {
        if (request.wireRunId() != null) {
            throw new ValidationException("Activity %s is measured on elements, not on a wire run".formatted(activity.getCode()));
        }
        if (request.elementIds() == null || request.elementIds().isEmpty()) {
            throw new ValidationException("Say the elements %s was done on (elementIds)".formatted(activity.getCode()));
        }
        if (request.quantity() != null && request.quantity().compareTo(BigDecimal.ONE) != 0) {
            throw new ValidationException("Activity %s is measured in units: one per element, without a quantity".formatted(activity.getCode()));
        }
        Set<UUID> ids = new HashSet<>(request.elementIds());
        if (ids.size() != request.elementIds().size()) {
            throw new ValidationException("An element is twice in the list");
        }
        Map<UUID, WorkElement> elements = elementRepository.findAllById(ids).stream()
                .collect(Collectors.toMap(WorkElement::getId, Function.identity()));
        Map<UUID, Set<UUID>> done = doneActivities(ids);
        List<WorkActivity> sameScope = activityRepository.findAllByOrderBySortOrderAscCodeAsc().stream()
                .filter(candidate -> candidate.getScope() == activity.getScope() && Boolean.TRUE.equals(candidate.getActive()))
                .toList();

        // Se inserta en orden de id, no en el de la peticion: dos partes que registran los mismos elementos a la vez
        // en distinto orden se esperarian uno a otro en el indice unico (un interbloqueo, 500 en vez de 409). En el
        // orden de su texto, que es el de PostgreSQL y no el de UUID.compareTo (con signo): lo marcado a mano se
        // inserta en ese (ProgressMarkingRepository).
        Map<UUID, ProgressEntryResponse> recordedById = new HashMap<>();
        for (UUID elementId : request.elementIds().stream().sorted(Comparator.comparing(UUID::toString)).toList()) {
            WorkElement element = Optional.ofNullable(elements.get(elementId))
                    .orElseThrow(() -> new NotFoundException("Work element", elementId));
            requireRecordable(report, activity, element);
            entryRepository.findByActivityAndElement(activity.getId(), elementId).ifPresent(existing -> {
                throw new ProgressRuleException("%s already has '%s' recorded, %s".formatted(element.getCode(), activity.getName(),
                        existing.getReport() == null ? "marked as done by hand, without a daily report"
                                : "in daily report " + existing.getReport().getCode()));
            });
            ProgressEntry entry = entryRepository.save(ProgressEntry.builder()
                    .report(report)
                    .activity(activity)
                    .element(element)
                    .quantity(BigDecimal.ONE)
                    .notes(normalize(request.notes()))
                    .build());
            // Cada una se escribe ya: aqui salta el indice unico si otro parte registro lo mismo a la vez (409).
            entryRepository.flush();
            recordedById.put(elementId, toResponse(entry, previousNotDone(activity, element, sameScope, done.getOrDefault(elementId, Set.of()))));
        }
        return request.elementIds().stream().map(recordedById::get).toList();
    }

    /** Una actividad que se mide en metros, sobre un canton: con su fila bloqueada, para que la suma no pase de su longitud. */
    private ProgressEntryResponse recordOnWireRun(DailyReport report, WorkActivity activity, ProgressEntriesRequest request) {
        if (request.elementIds() != null && !request.elementIds().isEmpty()) {
            throw new ValidationException("Activity %s is measured on a wire run, not on elements".formatted(activity.getCode()));
        }
        if ((request.fromKp() == null) != (request.toKp() == null)) {
            throw new ValidationException("Say both kp of the stretch (fromKp, toKp), or neither");
        }
        boolean located = request.fromKp() != null;
        if (located && request.fromKp().compareTo(request.toKp()) == 0) {
            throw new ValidationException("The stretch needs two different kp (fromKp, toKp)");
        }
        // Con el tramo y sin metros, los metros son su distancia.
        BigDecimal quantity = request.quantity() != null ? request.quantity()
                : located ? request.toKp().subtract(request.fromKp()).abs() : null;
        if (request.wireRunId() == null || quantity == null) {
            throw new ValidationException("Say the wire run and the metres of %s (wireRunId, and quantity or fromKp and toKp)"
                    .formatted(activity.getCode()));
        }
        WireRun run = wireRunRepository.findByIdForUpdate(request.wireRunId())
                .orElseThrow(() -> new NotFoundException("Wire run", request.wireRunId()));
        if (!Boolean.TRUE.equals(run.getEnabled())) {
            throw new ValidationException("Wire run %s is disabled: nothing is recorded on it".formatted(run.getCode()));
        }
        if (!activity.appliesTo(run.getSystem())) {
            throw new ValidationException("'%s' does not apply to wire run %s (%s)".formatted(activity.getName(), run.getCode(), run.getSystem()));
        }
        Long packageOfRun = elementRepository.findExecutionPackageOfTrack(run.getTrackId()).orElse(null);
        if (!report.getExecutionPackageId().equals(packageOfRun)) {
            throw new ValidationException("Wire run %s is not of execution package %d, the one of this report".formatted(run.getCode(),
                    report.getExecutionPackageId()));
        }
        if (located) {
            BigDecimal low = run.getStartKp().min(run.getEndKp());
            BigDecimal high = run.getStartKp().max(run.getEndKp());
            if (request.fromKp().min(request.toKp()).compareTo(low) < 0 || request.fromKp().max(request.toKp()).compareTo(high) > 0) {
                throw new ProgressRuleException("Wire run %s goes from kp %s to kp %s: the stretch %s - %s is not within it".formatted(run.getCode(),
                        run.getStartKp().toPlainString(), run.getEndKp().toPlainString(), request.fromKp().toPlainString(),
                        request.toKp().toPlainString()));
            }
        }
        BigDecimal already = entryRepository.sumOnWireRun(activity.getId(), run.getId());
        if (already.add(quantity).compareTo(run.getLengthM()) > 0) {
            throw new ProgressRuleException("Wire run %s is %s m long and '%s' already has %s m recorded: %s m more do not fit"
                    .formatted(run.getCode(), run.getLengthM().toPlainString(), activity.getName(), already.toPlainString(),
                            quantity.toPlainString()));
        }
        ProgressEntry entry = entryRepository.saveAndFlush(ProgressEntry.builder()
                .report(report)
                .activity(activity)
                .wireRun(run)
                .quantity(quantity)
                .fromKp(request.fromKp())
                .toKp(request.toKp())
                .notes(normalize(request.notes()))
                .build());
        return toResponse(entry, null);
    }

    /** El elemento es del tipo de la actividad, esta activo, es del paquete del parte y la actividad le aplica. */
    private static void requireRecordable(DailyReport report, WorkActivity activity, WorkElement element) {
        if (element.getType() != activity.getScope().elementType()) {
            throw new ValidationException("'%s' is measured on a %s, and %s is a %s".formatted(activity.getName(), activity.getScope(),
                    element.getCode(), element.getType()));
        }
        if (!element.isEnabled()) {
            throw new ValidationException("%s was removed at the source: nothing is recorded on it".formatted(element.getCode()));
        }
        if (!report.getExecutionPackageId().equals(element.getExecutionPackageId())) {
            throw new ValidationException("%s is not of execution package %d, the one of this report".formatted(element.getCode(),
                    report.getExecutionPackageId()));
        }
        if (!element.admits(activity.getApplicability())) {
            throw new ValidationException("'%s' does not apply to %s (%s)".formatted(activity.getName(), element.getCode(),
                    activity.getApplicability()));
        }
    }

    /**
     * El aviso de la actividad anterior sin hacer: la ultima de las que van antes, se miden sobre lo mismo y
     * le aplican a ese elemento. Es un aviso, no un rechazo: la obra no siempre va en orden.
     */
    private static String previousNotDone(WorkActivity activity, WorkElement element, List<WorkActivity> sameScope, Set<UUID> done) {
        WorkActivity previous = null;
        for (WorkActivity candidate : sameScope) {
            if (candidate.getSortOrder() < activity.getSortOrder() && element.admits(candidate.getApplicability())) {
                previous = candidate;
            }
        }
        if (previous == null || done.contains(previous.getId())) {
            return null;
        }
        return "'%s' is not recorded on %s yet".formatted(previous.getName(), element.getCode());
    }

    private Map<UUID, Set<UUID>> doneActivities(Set<UUID> elementIds) {
        Map<UUID, Set<UUID>> done = new HashMap<>();
        for (Object[] row : entryRepository.findDoneActivitiesOfElements(elementIds)) {
            done.computeIfAbsent((UUID) row[0], ignored -> new HashSet<>()).add((UUID) row[1]);
        }
        return done;
    }

    /** 409 si el equipo ya tiene un parte de esa fecha y ese turno. */
    private void requireFree(ProductionTeam team, LocalDate date, WorkShift shift, UUID except) {
        repository.findByTeamAndDateAndShift(team.getId(), date, shift)
                .filter(existing -> !existing.getId().equals(except))
                .ifPresent(existing -> {
                    throw new ReportRuleException("Team %s already has a daily report for %s %s: %s".formatted(team.getCode(), date, shift,
                            existing.getCode()));
                });
    }

    private DailyReport locked(UUID id) {
        return repository.findByIdForUpdate(id).orElseThrow(() -> new NotFoundException("Daily report", id));
    }

    /** El parte bloqueado, dentro del ambito de quien escribe y en borrador. */
    private DailyReport editable(UUID id) {
        DailyReport report = locked(id);
        scope.requireCanWrite(report.getTeam());
        ReportRules.editViolation(report.getStatus().name()).ifPresent(reason -> {
            throw new ReportRuleException("Daily report %s: %s".formatted(report.getCode(), reason));
        });
        return report;
    }

    /** Cambiar las personas o las lineas de un parte cambia el parte: sube su version, para que quien lo tenia leido lo sepa. */
    private DailyReport touch(DailyReport report) {
        entityManager.lock(report, LockModeType.PESSIMISTIC_FORCE_INCREMENT);
        entityManager.flush();
        return report;
    }

    private void publish(DailyReport report, String eventName) {
        List<DailyReportPerson> people = personRepository.findByReport(report.getId());
        events.publish(ProductionEvents.dailyReport(report, entryRepository.countByReport(report.getId()), people.size(),
                hours(people), vehicleRepository.findByReport(report.getId()), eventName));
    }

    private static DailyReportPerson person(DailyReport report, ProductionTeam team, TeamPerson person, BigDecimal hours) {
        ReportPersonRole role = team.getLeader() != null && team.getLeader().personId().equals(person.personId())
                ? ReportPersonRole.LEADER
                : team.crew().stream().anyMatch(member -> member.personId().equals(person.personId()))
                ? ReportPersonRole.LINEMAN : ReportPersonRole.REINFORCEMENT;
        return DailyReportPerson.builder()
                .report(report)
                .personId(person.personId())
                .personCode(person.code())
                .fullName(person.fullName())
                .username(person.username())
                .role(role)
                .hours(hours)
                .build();
    }

    private static BigDecimal hours(List<DailyReportPerson> people) {
        return people.stream().map(DailyReportPerson::getHours).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private DailyReportResponse toResponse(DailyReport report) {
        return toResponse(report, personRepository.findByReport(report.getId()), entryRepository.findByReport(report.getId()),
                vehicleRepository.findByReport(report.getId()));
    }

    private DailyReportResponse toResponse(DailyReport report, List<DailyReportPerson> people, List<ProgressEntry> entries,
                                           List<DailyReportVehicle> vehicles) {
        ProductionTeam team = report.getTeam();
        return new DailyReportResponse(report.getId(), report.getCode(), report.getReportDate(), report.getShift(), report.getStatus(),
                team.getId(), team.getCode(), team.getName(), report.getExecutionPackageId(), report.getNotes(), report.getIncidents(),
                people.stream().map(person -> new ReportPersonResponse(person.getPersonId(), person.getPersonCode(), person.getFullName(),
                        person.getUsername(), person.getRole(), person.getHours())).toList(),
                hours(people), entries.stream().map(entry -> toResponse(entry, null)).toList(),
                materialRepository.findByReport(report.getId()).stream().map(MaterialUsageServiceImpl::toResponse).toList(),
                report.getSubmittedAt(), report.getSubmittedBy(), report.getApprovedAt(), report.getApprovedBy(), report.getRejectedAt(),
                report.getRejectedBy(), report.getRejectionReason(), report.getVersion(), auditableMapper.toAuditMetadata(report),
                vehicles.stream().map(vehicle -> new ReportVehicleResponse(vehicle.getVehicleId(), vehicle.getVehicleCode(),
                        vehicle.getVehicleName())).toList());
    }

    static ProgressEntryResponse toResponse(ProgressEntry entry, String warning) {
        WorkActivity activity = entry.getActivity();
        WorkElement element = entry.getElement();
        WireRun run = entry.getWireRun();
        return new ProgressEntryResponse(entry.getId(), activity.getCode(), activity.getName(), WorkUnit.of(activity.getScope()),
                element == null ? null : new ProgressEntryResponse.ElementRef(element.getId(), element.getType(), element.getCode(),
                        element.getTrackId(), element.getKp(), element.isEnabled()),
                run == null ? null : new ProgressEntryResponse.WireRunRef(run.getId(), run.getCode(), run.getTrackId(), run.getLengthM()),
                entry.getQuantity(), entry.getNotes(), warning, entry.getFromKp(), entry.getToKp());
    }

    private static String normalize(String text) {
        return text == null || text.isBlank() ? null : text.trim();
    }
}
