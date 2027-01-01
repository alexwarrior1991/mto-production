package com.alejandro.mtoproduction.infrastructure.persistence.repository;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.util.Map;
import java.util.stream.Collectors;

/**
 * Los nombres de los paquetes y las vias de {@code mto-configuration} ({@code V18}): una foto que escriben sus eventos y
 * leen el panel y sus informes. SQL nativo, sin entidad: nadie la modifica por la API.
 */
@Repository
@RequiredArgsConstructor
public class InfrastructureNameRepository {

    /** Que se nombra. El id solo no basta: el paquete 5 y la via 5 existen a la vez. */
    public enum Kind {
        EXECUTION_PACKAGE,
        TRACK
    }

    private final JdbcClient jdbc;

    /**
     * La marca de agua se compara dentro de la sentencia: un evento mas antiguo que lo aplicado no toca la fila. Uno sin
     * numero de secuencia se aplica y conserva la marca.
     *
     * @return {@code false} si se descarto por antiguo
     */
    public boolean upsert(Kind kind, long sourceId, String name, Long sequenceNumber) {
        return jdbc.sql("""
                        insert into infrastructure_name (kind, source_id, name, source_sequence_number, updated_at)
                        values (:kind, :sourceId, :name, cast(:sequenceNumber as bigint), now())
                        on conflict (kind, source_id) do update
                           set name = excluded.name,
                               source_sequence_number = coalesce(excluded.source_sequence_number, infrastructure_name.source_sequence_number),
                               updated_at = now()
                         where infrastructure_name.source_sequence_number is null
                            or excluded.source_sequence_number is null
                            or excluded.source_sequence_number >= infrastructure_name.source_sequence_number
                        """)
                .param("kind", kind.name())
                .param("sourceId", sourceId)
                .param("name", name)
                .param("sequenceNumber", sequenceNumber)
                .update() == 1;
    }

    /** Todos los de una clase, por su id: son unos cientos en toda la obra. */
    public Map<Long, String> findAll(Kind kind) {
        return jdbc.sql("select source_id, name from infrastructure_name where kind = :kind")
                .param("kind", kind.name())
                .query((row, index) -> Map.entry(row.getLong("source_id"), row.getString("name")))
                .list().stream().collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue));
    }
}
