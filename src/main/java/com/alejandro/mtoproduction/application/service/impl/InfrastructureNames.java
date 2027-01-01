package com.alejandro.mtoproduction.application.service.impl;

import com.alejandro.mtoproduction.domain.model.NaturalOrder;
import com.alejandro.mtoproduction.infrastructure.persistence.repository.InfrastructureNameRepository;
import com.alejandro.mtoproduction.infrastructure.persistence.repository.InfrastructureNameRepository.Kind;

import java.util.Comparator;
import java.util.Map;

/** Los nombres que se conocen de los paquetes y las vias; del que no, nulo, y quien lo escribe usa el id. */
record InfrastructureNames(Map<Long, String> packages, Map<Long, String> tracks) {

    private static final Comparator<Long> BY_ID = Comparator.nullsLast(Comparator.naturalOrder());

    static InfrastructureNames read(InfrastructureNameRepository repository) {
        return new InfrastructureNames(repository.findAll(Kind.EXECUTION_PACKAGE), repository.findAll(Kind.TRACK));
    }

    String ofPackage(Long id) {
        return packages.get(id);
    }

    String ofTrack(Long id) {
        return tracks.get(id);
    }

    /** Por el nombre del paquete y el de la via, como los leeria una persona; lo que no tiene nombre, detras y por su id. */
    Comparator<WorkPlace> byName() {
        return Comparator.comparing((WorkPlace place) -> ofPackage(place.executionPackageId()), NaturalOrder.INSTANCE)
                .thenComparing(WorkPlace::executionPackageId, BY_ID)
                .thenComparing(place -> ofTrack(place.trackId()), NaturalOrder.INSTANCE)
                .thenComparing(WorkPlace::trackId, BY_ID);
    }
}
