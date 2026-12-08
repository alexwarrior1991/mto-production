package com.alejandro.mtoproduction.infrastructure.persistence.repository;

import com.alejandro.mtoproduction.infrastructure.persistence.entity.WorkElement;
import com.alejandro.mtoproduction.infrastructure.persistence.entity.WorkElementType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Lo que hay que construir. Se lee con JPA y solo se escribe aqui, con SQL nativo y la marca de la secuencia
 * dentro de la sentencia: nunca leer y luego escribir, que dejaria pasar a la vez dos entregas o una tardia.
 *
 * <p>La secuencia del outbox de {@code mto-configuration} es global y creciente, asi que una menor describe
 * un estado anterior. Sin secuencia el evento se aplica y conserva la guardada; una igual (una reentrega, o
 * las mensulas que lista el evento de su perfil) se aplica otra vez. Cada metodo devuelve cuantas filas
 * escribio: 0 es un evento anterior a lo guardado.</p>
 */
public interface WorkElementRepository extends JpaRepository<WorkElement, UUID>, JpaSpecificationExecutor<WorkElement> {

    String NEWER = """
             where work_element.source_sequence_number is null
                or excluded.source_sequence_number is null
                or excluded.source_sequence_number >= work_element.source_sequence_number
            """;

    Optional<WorkElement> findByTypeAndSourceEntityId(WorkElementType type, Long sourceEntityId);

    /** Los perfiles de una via en su orden fisico: de sus anclajes sale la propuesta de cantones. */
    @Query("""
            select element from WorkElement element
             where element.trackId = :trackId and element.type = :type and element.enabled = true
             order by element.orderInTrack asc nulls last, element.kp asc nulls last, element.id asc
            """)
    List<WorkElement> findEnabledOfTrack(@Param("trackId") Long trackId, @Param("type") WorkElementType type);

    /** Todo lo de una via, tambien lo retirado en el origen: la tira lo ensena si tiene algo registrado. */
    @Query("select element from WorkElement element where element.trackId = :trackId")
    List<WorkElement> findAllOfTrack(@Param("trackId") Long trackId);

    /** Las vias que pasan por una estacion (sea la primera de la via o no) y tienen algun perfil activo. */
    @Query(value = """
            select distinct station.track_id
            from track_station station
            where station.station_id = :stationId
              and exists (select 1 from work_element element
                          where element.type = 'PROFILE' and element.enabled and element.track_id = station.track_id)
            """, nativeQuery = true)
    List<Long> findTrackIdsOfStation(@Param("stationId") Long stationId);

    /** Apunta las estaciones de una via; las que ya estaban no cambian. {@code stationIds}, como literal de array. */
    @Modifying
    @Query(value = """
            insert into track_station (track_id, station_id)
            select :trackId, station_id from unnest(cast(:stationIds as bigint[])) as station_id
            on conflict do nothing
            """, nativeQuery = true)
    int addStationsOfTrack(@Param("trackId") Long trackId, @Param("stationIds") String stationIds);

    /** Quita de una via las estaciones por las que ya no pasa. */
    @Modifying
    @Query(value = "delete from track_station where track_id = :trackId and station_id <> all(cast(:stationIds as bigint[]))",
            nativeQuery = true)
    int removeOtherStationsOfTrack(@Param("trackId") Long trackId, @Param("stationIds") String stationIds);

    /** El paquete de una via, que dicen sus perfiles; vacio si aun no ha llegado ninguno. */
    @Query(value = "select execution_package_id from track_execution_package where track_id = :trackId", nativeQuery = true)
    Optional<Long> findExecutionPackageOfTrack(@Param("trackId") Long trackId);

    @Modifying
    @Query(value = """
            insert into work_element (
                type, source_entity_id, code, track_id, execution_package_id, station_id, kp, order_in_track,
                has_foundation, has_anchorage, has_portal, foundation_code, pole_type_code, portal_code,
                anchorage_codes, sectioning_codes, profile_status, rigid, support_type_code, enabled, source_sequence_number
            ) values (
                'PROFILE', :id, :code, :trackId, :executionPackageId, :stationId, :kp, :orderInTrack,
                :hasFoundation, :hasAnchorage, :hasPortal, :foundationCode, :poleTypeCode, :portalCode,
                :anchorageCodes, :sectioningCodes, :profileStatus, :rigid, :supportTypeCode, :enabled, :sequenceNumber
            ) on conflict (type, source_entity_id) do update
               set code = excluded.code,
                   track_id = excluded.track_id,
                   execution_package_id = excluded.execution_package_id,
                   station_id = excluded.station_id,
                   kp = excluded.kp,
                   order_in_track = excluded.order_in_track,
                   has_foundation = excluded.has_foundation,
                   has_anchorage = excluded.has_anchorage,
                   has_portal = excluded.has_portal,
                   foundation_code = excluded.foundation_code,
                   pole_type_code = excluded.pole_type_code,
                   portal_code = excluded.portal_code,
                   anchorage_codes = excluded.anchorage_codes,
                   sectioning_codes = excluded.sectioning_codes,
                   profile_status = excluded.profile_status,
                   rigid = excluded.rigid,
                   support_type_code = excluded.support_type_code,
                   enabled = excluded.enabled,
                   source_sequence_number = coalesce(excluded.source_sequence_number, work_element.source_sequence_number),
                   updated_at = now()
            """ + NEWER, nativeQuery = true)
    int upsertProfile(
            @Param("id") Long id,
            @Param("code") String code,
            @Param("trackId") Long trackId,
            @Param("executionPackageId") Long executionPackageId,
            @Param("stationId") Long stationId,
            @Param("kp") BigDecimal kp,
            @Param("orderInTrack") Integer orderInTrack,
            @Param("hasFoundation") boolean hasFoundation,
            @Param("hasAnchorage") boolean hasAnchorage,
            @Param("hasPortal") boolean hasPortal,
            @Param("foundationCode") String foundationCode,
            @Param("poleTypeCode") String poleTypeCode,
            @Param("portalCode") String portalCode,
            @Param("anchorageCodes") String anchorageCodes,
            @Param("sectioningCodes") String sectioningCodes,
            @Param("profileStatus") String profileStatus,
            @Param("rigid") boolean rigid,
            @Param("supportTypeCode") String supportTypeCode,
            @Param("enabled") boolean enabled,
            @Param("sequenceNumber") Long sequenceNumber
    );

    /**
     * Lo que un perfil propaga a sus mensulas: su via, su paquete, su kp y su orden. Una mensula no los
     * trae en su evento (solo la via y el kp) y no se republica cuando su perfil cambia de via o de paquete.
     */
    @Modifying
    @Query(value = """
            update work_element
               set track_id = :trackId,
                   execution_package_id = :executionPackageId,
                   station_id = :stationId,
                   kp = :kp,
                   order_in_track = :orderInTrack,
                   rigid = :rigid,
                   updated_at = now()
             where type = 'CANTILEVER' and parent_source_id = :profileId
            """, nativeQuery = true)
    int propagateProfileToCantilevers(
            @Param("profileId") Long profileId,
            @Param("trackId") Long trackId,
            @Param("executionPackageId") Long executionPackageId,
            @Param("stationId") Long stationId,
            @Param("kp") BigDecimal kp,
            @Param("orderInTrack") Integer orderInTrack,
            @Param("rigid") boolean rigid
    );

    /**
     * Un seccionador de poste que llego antes que su perfil se quedo sin via, sin kp y sin orden (su evento solo
     * trae los suyos propios): los toma de su poste cuando llega. Solo lo que le falta: la via y el kp que trajo
     * son suyos. Su paquete se lo da despues {@link #propagatePackageToTrack}.
     */
    @Modifying
    @Query(value = """
            update work_element
               set track_id = coalesce(track_id, :trackId),
                   kp = coalesce(kp, :kp),
                   order_in_track = :orderInTrack,
                   updated_at = now()
             where type = 'DISCONNECTOR' and parent_source_id = :profileId
               and (track_id is null or kp is null or order_in_track is distinct from :orderInTrack)
            """, nativeQuery = true)
    int propagateProfileToDisconnectors(
            @Param("profileId") Long profileId,
            @Param("trackId") Long trackId,
            @Param("kp") BigDecimal kp,
            @Param("orderInTrack") Integer orderInTrack
    );

    /**
     * El paquete de una via llega a sus seccionadores y aisladores: su evento no lo trae, y pasar una via a
     * otro paquete solo republica sus perfiles.
     */
    @Modifying
    @Query(value = """
            update work_element
               set execution_package_id = :executionPackageId, updated_at = now()
             where type in ('DISCONNECTOR', 'SECTION_INSULATOR')
               and track_id = :trackId
               and execution_package_id is distinct from :executionPackageId
            """, nativeQuery = true)
    int propagatePackageToTrack(@Param("trackId") Long trackId, @Param("executionPackageId") Long executionPackageId);

    /**
     * Una mensula por su propio evento. Su via, su paquete, su kp y su orden son los de su perfil si ya ha
     * llegado; si no, la via y el kp que trae su evento, hasta que su perfil llegue y los propague.
     */
    @Modifying
    @Query(value = """
            insert into work_element (
                type, source_entity_id, code, parent_source_id, track_id, execution_package_id, station_id, kp,
                order_in_track, rigid, enabled, source_sequence_number
            )
            select 'CANTILEVER', :id, :code, cast(:profileId as bigint),
                   coalesce(profile.track_id, cast(:trackId as bigint)), profile.execution_package_id, profile.station_id,
                   coalesce(profile.kp, cast(:kp as numeric)), profile.order_in_track, coalesce(profile.rigid, false), :enabled,
                   cast(:sequenceNumber as bigint)
              from (select 1) one
              left join work_element profile
                on profile.type = 'PROFILE' and profile.source_entity_id = cast(:profileId as bigint)
            on conflict (type, source_entity_id) do update
               set code = excluded.code,
                   parent_source_id = coalesce(excluded.parent_source_id, work_element.parent_source_id),
                   track_id = coalesce(excluded.track_id, work_element.track_id),
                   execution_package_id = coalesce(excluded.execution_package_id, work_element.execution_package_id),
                   station_id = coalesce(excluded.station_id, work_element.station_id),
                   kp = coalesce(excluded.kp, work_element.kp),
                   order_in_track = coalesce(excluded.order_in_track, work_element.order_in_track),
                   -- El de su apoyo, si ya ha llegado; si no, el que tuviera.
                   rigid = coalesce((select apoyo.rigid from work_element apoyo
                                      where apoyo.type = 'PROFILE' and apoyo.source_entity_id = excluded.parent_source_id),
                                    work_element.rigid),
                   enabled = excluded.enabled,
                   source_sequence_number = coalesce(excluded.source_sequence_number, work_element.source_sequence_number),
                   updated_at = now()
            """ + NEWER, nativeQuery = true)
    int upsertCantilever(
            @Param("id") Long id,
            @Param("code") String code,
            @Param("profileId") Long profileId,
            @Param("trackId") Long trackId,
            @Param("kp") BigDecimal kp,
            @Param("enabled") boolean enabled,
            @Param("sequenceNumber") Long sequenceNumber
    );

    /**
     * Una mensula que lista el evento de su perfil (lo que trae el republicado): la da de alta con lo de su
     * perfil, y si ya existia no le toca el codigo, que solo sabe su propio evento.
     */
    @Modifying
    @Query(value = """
            insert into work_element (
                type, source_entity_id, code, parent_source_id, track_id, execution_package_id, station_id, kp,
                order_in_track, rigid, enabled, source_sequence_number
            ) values (
                'CANTILEVER', :id, :code, :profileId, :trackId, :executionPackageId, :stationId, :kp,
                :orderInTrack, :rigid, true, :sequenceNumber
            ) on conflict (type, source_entity_id) do update
               set parent_source_id = excluded.parent_source_id,
                   track_id = excluded.track_id,
                   execution_package_id = excluded.execution_package_id,
                   station_id = excluded.station_id,
                   kp = excluded.kp,
                   order_in_track = excluded.order_in_track,
                   rigid = excluded.rigid,
                   enabled = true,
                   source_sequence_number = coalesce(excluded.source_sequence_number, work_element.source_sequence_number),
                   updated_at = now()
            """ + NEWER, nativeQuery = true)
    int upsertCantileverOfProfile(
            @Param("id") Long id,
            @Param("code") String code,
            @Param("profileId") Long profileId,
            @Param("trackId") Long trackId,
            @Param("executionPackageId") Long executionPackageId,
            @Param("stationId") Long stationId,
            @Param("kp") BigDecimal kp,
            @Param("orderInTrack") Integer orderInTrack,
            @Param("rigid") boolean rigid,
            @Param("sequenceNumber") Long sequenceNumber
    );

    /**
     * Un seccionador. En un poste, su via y su kp son los del poste salvo que traiga los suyos; su paquete es
     * el de su via, que dicen sus perfiles.
     */
    @Modifying
    @Query(value = """
            insert into work_element (
                type, source_entity_id, code, parent_source_id, track_id, execution_package_id, station_id, kp,
                order_in_track, enabled, source_sequence_number
            )
            select 'DISCONNECTOR', :id, :code, cast(:profileId as bigint),
                   coalesce(cast(:trackId as bigint), profile.track_id),
                   (select package.execution_package_id from track_execution_package package
                     where package.track_id = coalesce(cast(:trackId as bigint), profile.track_id)),
                   cast(:stationId as bigint), coalesce(cast(:kp as numeric), profile.kp), profile.order_in_track,
                   :enabled, cast(:sequenceNumber as bigint)
              from (select 1) one
              left join work_element profile
                on profile.type = 'PROFILE' and profile.source_entity_id = cast(:profileId as bigint)
            on conflict (type, source_entity_id) do update
               set code = excluded.code,
                   parent_source_id = excluded.parent_source_id,
                   track_id = excluded.track_id,
                   execution_package_id = coalesce(excluded.execution_package_id, work_element.execution_package_id),
                   station_id = excluded.station_id,
                   kp = excluded.kp,
                   order_in_track = excluded.order_in_track,
                   enabled = excluded.enabled,
                   source_sequence_number = coalesce(excluded.source_sequence_number, work_element.source_sequence_number),
                   updated_at = now()
            """ + NEWER, nativeQuery = true)
    int upsertDisconnector(
            @Param("id") Long id,
            @Param("code") String code,
            @Param("profileId") Long profileId,
            @Param("trackId") Long trackId,
            @Param("stationId") Long stationId,
            @Param("kp") BigDecimal kp,
            @Param("enabled") boolean enabled,
            @Param("sequenceNumber") Long sequenceNumber
    );

    /** Un aislador de seccion: su via y su kp son suyos; su paquete, el de su via. */
    @Modifying
    @Query(value = """
            insert into work_element (
                type, source_entity_id, code, track_id, execution_package_id, station_id, kp, enabled, source_sequence_number
            ) values (
                'SECTION_INSULATOR', :id, :code, :trackId,
                (select package.execution_package_id from track_execution_package package where package.track_id = :trackId),
                :stationId, :kp, :enabled, :sequenceNumber
            ) on conflict (type, source_entity_id) do update
               set code = excluded.code,
                   track_id = excluded.track_id,
                   execution_package_id = coalesce(excluded.execution_package_id, work_element.execution_package_id),
                   station_id = excluded.station_id,
                   kp = excluded.kp,
                   enabled = excluded.enabled,
                   source_sequence_number = coalesce(excluded.source_sequence_number, work_element.source_sequence_number),
                   updated_at = now()
            """ + NEWER, nativeQuery = true)
    int upsertSectionInsulator(
            @Param("id") Long id,
            @Param("code") String code,
            @Param("trackId") Long trackId,
            @Param("stationId") Long stationId,
            @Param("kp") BigDecimal kp,
            @Param("enabled") boolean enabled,
            @Param("sequenceNumber") Long sequenceNumber
    );

    /**
     * Un {@code DELETED} cuyos {@code values} no bastan para el upsert: desactiva lo que ya se conocia, y
     * avanza la marca aunque ya estuviera desactivado. Lo registrado sobre el elemento no se toca.
     *
     * <p>Del que nunca se vio deja una lapida (desactivado, con {@code #id} por codigo y su marca): sin ella, un
     * alta mas vieja que llegara despues (un mensaje reprocesado desde la DLQ) lo daria de alta activo. Sin
     * numero de secuencia no hay marca que guardar, y no se inserta nada.</p>
     */
    @Modifying
    @Query(value = """
            insert into work_element (type, source_entity_id, code, enabled, source_sequence_number)
            select cast(:type as work_element_type), :id, '#' || cast(:id as text), false, cast(:sequenceNumber as bigint)
             where cast(:sequenceNumber as bigint) is not null
                or exists (select 1 from work_element known
                            where known.type = cast(:type as work_element_type) and known.source_entity_id = :id)
            on conflict (type, source_entity_id) do update
               set enabled = false,
                   source_sequence_number = coalesce(excluded.source_sequence_number, work_element.source_sequence_number),
                   updated_at = now()
            """ + NEWER, nativeQuery = true)
    int deactivate(@Param("type") String type, @Param("id") Long id, @Param("sequenceNumber") Long sequenceNumber);

    /**
     * Una via borrada: todo lo suyo deja de contar. Avanza la marca de lo que desactiva, porque la secuencia
     * de {@code mto-configuration} es global: el {@code DELETED} de cada cosa, que llega detras, ya no cambia
     * nada, y un evento anterior al borrado no lo resucita.
     */
    @Modifying
    @Query(value = """
            update work_element
               set enabled = false,
                   source_sequence_number = coalesce(cast(:sequenceNumber as bigint), source_sequence_number),
                   updated_at = now()
             where track_id = :trackId
               and enabled
               and (source_sequence_number is null
                    or cast(:sequenceNumber as bigint) is null
                    or cast(:sequenceNumber as bigint) >= source_sequence_number)
            """, nativeQuery = true)
    int deactivateByTrack(@Param("trackId") Long trackId, @Param("sequenceNumber") Long sequenceNumber);
}
