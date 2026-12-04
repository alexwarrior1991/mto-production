package com.alejandro.mtoproduction.infrastructure.persistence.repository;

import com.alejandro.mtoproduction.infrastructure.persistence.entity.WireRun;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface WireRunRepository extends JpaRepository<WireRun, UUID>, JpaSpecificationExecutor<WireRun> {

    boolean existsByTrackIdAndCodeIgnoreCase(Long trackId, String code);

    List<WireRun> findByTrackIdOrderByStartKpAscIdAsc(Long trackId);

    /**
     * El canton con su fila bloqueada: los metros que se registran sobre el se suman con el bloqueado, para
     * que dos partes a la vez no pasen entre los dos de su longitud.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select run from WireRun run where run.id = :id")
    Optional<WireRun> findByIdForUpdate(@Param("id") UUID id);
}
