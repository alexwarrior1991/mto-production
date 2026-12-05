package com.alejandro.mtoproduction.application.service.impl;

import com.alejandro.mtoproduction.application.exception.ScopeDeniedException;
import com.alejandro.mtoproduction.configuration.security.CurrentUserService;
import com.alejandro.mtoproduction.configuration.security.SecurityRoles;
import com.alejandro.mtoproduction.infrastructure.persistence.entity.ProductionTeam;
import com.alejandro.mtoproduction.infrastructure.persistence.repository.ProductionTeamRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * El ambito de quien escribe un parte: tener {@code production-write} no basta para escribir el de
 * cualquier equipo. Es la idea de {@code MaintenanceScope} de {@code mto-maintenance}, mas simple: aqui las
 * personas se conocen solo por los equipos de construccion en los que figuran.
 *
 * <ul>
 *   <li><strong>Sin limite</strong>: quien lleva {@code production-supervise}, quien no figura (por su
 *       nombre de usuario, sin distinguir mayusculas) en ningun equipo de construccion activo, lo que corre
 *       sin token, y todo con {@code app.scope.enabled=false}.</li>
 *   <li><strong>Limitado</strong>: quien figura en alguno, a los partes de sus equipos (como jefe,
 *       supervisor, jefe de supervisores o lineman).</li>
 * </ul>
 *
 * <p>Leer nunca se limita. Se calcula aqui, sin llamar a nadie.</p>
 */
@Component
@RequiredArgsConstructor
class ProductionScope {

    private final ProductionTeamRepository teamRepository;
    private final CurrentUserService currentUser;

    @Value("${app.scope.enabled:true}")
    private boolean enabled = true;

    /** 403 {@code SCP-403} si quien escribe figura en algun equipo y el parte es de otro. */
    void requireCanWrite(ProductionTeam team) {
        if (!enabled || currentUser.hasRole(SecurityRoles.PRODUCTION_SUPERVISE)) {
            return;
        }
        Optional<String> username = currentUser.getUsername();
        if (username.isEmpty()) {
            return;
        }
        List<ProductionTeam> own = teamRepository.findActiveByUsername(username.get().toLowerCase(Locale.ROOT));
        if (own.isEmpty() || own.stream().anyMatch(candidate -> candidate.getId().equals(team.getId()))) {
            return;
        }
        throw new ScopeDeniedException("Team %s is out of your scope: you write the daily reports of %s".formatted(team.getCode(),
                String.join(", ", own.stream().map(ProductionTeam::getCode).toList())));
    }
}
