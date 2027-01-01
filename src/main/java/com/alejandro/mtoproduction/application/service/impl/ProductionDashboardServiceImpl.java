package com.alejandro.mtoproduction.application.service.impl;

import com.alejandro.mtoproduction.application.dto.progress.ProductionDashboardResponse;
import com.alejandro.mtoproduction.application.exception.ValidationException;
import com.alejandro.mtoproduction.application.service.ProductionDashboardService;
import com.alejandro.mtoproduction.domain.model.WorkPeriod;
import com.alejandro.mtoproduction.infrastructure.persistence.repository.InfrastructureNameRepository;
import com.alejandro.mtoproduction.infrastructure.persistence.repository.ProductionDashboardRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.Optional;
import java.util.stream.Stream;

/** Lee lo del ambito, decide el periodo y se lo da a {@link ProductionDashboardAssembler}, que es quien cuenta. */
@Service
@RequiredArgsConstructor
class ProductionDashboardServiceImpl implements ProductionDashboardService {

    private final WorkReader workReader;
    private final ProductionDashboardRepository repository;
    private final InfrastructureNameRepository nameRepository;
    private final Clock clock;

    @Override
    @Transactional(readOnly = true)
    public ProductionDashboardResponse dashboard(Long executionPackageId, Long trackId, LocalDate from, LocalDate to) {
        LocalDate today = LocalDate.now(clock);
        WorkData data = workReader.history(executionPackageId, trackId, today);
        WorkPeriod period = periodOf(data.progress(), from, to, today);
        return new ProductionDashboardAssembler(data, InfrastructureNames.read(nameRepository), period, today).assemble(clock.instant(),
                new WorkPlace(executionPackageId, trackId),
                repository.countReports(executionPackageId, trackId, period.from(), period.to()),
                repository.findTeamWork(executionPackageId, trackId, period.from(), period.to()));
    }

    /** El pedido; lo que no se diga, el de la obra, que llega como poco hasta hoy. */
    private static WorkPeriod periodOf(WorkProgress works, LocalDate from, LocalDate to, LocalDate today) {
        LocalDate last = to != null ? to : latest(works.plannedEnd(), today, from);
        LocalDate first = from != null ? from : earliest(works.firstDoneDay(), works.plannedStart(), today, last);
        if (from == null || to == null) {
            return WorkPeriod.ofTheWorks(first, last);
        }
        WorkPeriod period = new WorkPeriod(first, last);
        period.violation().ifPresent(reason -> {
            throw new ValidationException(reason);
        });
        return period;
    }

    private static LocalDate latest(Optional<LocalDate> plannedEnd, LocalDate today, LocalDate from) {
        return Stream.of(plannedEnd, Optional.of(today), Optional.ofNullable(from)).flatMap(Optional::stream).max(Comparator.naturalOrder()).orElseThrow();
    }

    private static LocalDate earliest(Optional<LocalDate> firstDone, Optional<LocalDate> plannedStart, LocalDate today, LocalDate last) {
        return Stream.of(firstDone, plannedStart, Optional.of(today), Optional.of(last)).flatMap(Optional::stream).min(Comparator.naturalOrder())
                .orElseThrow();
    }
}
