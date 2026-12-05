package com.alejandro.mtoproduction.application.service.impl;

import com.alejandro.mtoproduction.application.dto.team.TeamPersonResponse;
import com.alejandro.mtoproduction.application.dto.team.TeamResponse;
import com.alejandro.mtoproduction.application.exception.NotFoundException;
import com.alejandro.mtoproduction.application.service.TeamService;
import com.alejandro.mtoproduction.infrastructure.persistence.entity.ProductionTeam;
import com.alejandro.mtoproduction.infrastructure.persistence.entity.TeamPerson;
import com.alejandro.mtoproduction.infrastructure.persistence.repository.ProductionTeamRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
class TeamServiceImpl implements TeamService {

    private final ProductionTeamRepository repository;

    @Override
    @Transactional(readOnly = true)
    public List<TeamResponse> findAll(Boolean active, Long executionPackageId) {
        return repository.findAllByOrderByCodeAsc().stream()
                .filter(team -> active == null || team.isActive() == active)
                .filter(team -> executionPackageId == null || team.worksIn(executionPackageId))
                .map(TeamServiceImpl::toResponse)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public TeamResponse findById(UUID id) {
        return repository.findById(id).map(TeamServiceImpl::toResponse).orElseThrow(() -> new NotFoundException("Team", id));
    }

    static TeamResponse toResponse(ProductionTeam team) {
        return new TeamResponse(team.getId(), team.getCode(), team.getName(), team.isActive(),
                team.getExecutionPackageIds() == null ? List.of() : List.copyOf(team.getExecutionPackageIds()),
                person(team.getLeader()), person(team.getSupervisor()), person(team.getChiefSupervisor()),
                team.getMembers() == null ? List.of() : team.getMembers().stream().map(TeamServiceImpl::person).toList(),
                team.crew().stream().map(TeamServiceImpl::person).toList(), team.getDefaultVehicleCode());
    }

    static TeamPersonResponse person(TeamPerson person) {
        return person == null ? null
                : new TeamPersonResponse(person.personId(), person.code(), person.fullName(), person.username(), person.category());
    }
}
