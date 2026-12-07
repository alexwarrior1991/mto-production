package com.alejandro.mtoproduction.application.dto.progress;

import com.alejandro.mtoproduction.domain.model.TrackMapLayout;
import com.alejandro.mtoproduction.infrastructure.persistence.entity.WireSystem;
import com.alejandro.mtoproduction.infrastructure.persistence.entity.WorkElementType;
import com.alejandro.mtoproduction.infrastructure.persistence.entity.WorkStage;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * El mapa de produccion de una via: lo que las dos aplicaciones dibujan, ya calculado. Sus postes en el orden
 * fisico, con como esta cada una de sus partes (la cimentacion, el poste, sus mensulas); los vanos entre ellos,
 * con como esta el tendido del canton que los cubre; sus seccionadores y aisladores; y sus cantones, con donde
 * empiezan y acaban sobre el eje de los postes y lo tendido de cada actividad.
 *
 * <p>El eje son los postes a distancia uniforme: el poste {@code i} de la lista esta en la posicion {@code i},
 * y toda {@code position} es una posicion sobre ese eje (2.5 es la mitad del vano entre el tercero y el cuarto).
 * Solo cuenta lo de un parte enviado o aprobado; lo de un borrador se dice aparte ({@code draft}).</p>
 */
public record TrackMapResponse(
        Long trackId,
        Long executionPackageId,
        /** El avance ponderado de la via, de 0 a 1; nulo si no hay nada que construir. */
        BigDecimal ratio,
        List<Stage> stages,
        List<Pole> poles,
        List<Span> spans,
        List<Device> devices,
        List<WireRun> wireRuns
) {

    /** Una fase con algo que hacer en la via: su avance ponderado por el peso de sus actividades. */
    public record Stage(WorkStage stage, BigDecimal ratio, TrackMapLayout.State state) {
    }

    /**
     * Una parte de un poste, o un equipo: cuantas actividades le aplican, cuantas cuentan ya y cuantas estan en
     * un borrador, y los nombres de las que faltan, en el orden de la obra.
     */
    public record Part(TrackMapLayout.State state, int total, int done, int draft, List<String> pending) {
    }

    /**
     * Un poste. {@code parts} lleva solo las fases que le aplican ({@code FOUNDATION}, {@code POLE} y, si tiene
     * mensulas, {@code CANTILEVER}, que suma las de todas ellas; {@code cantileverParts} las da una a una).
     * {@code state} es nulo si no le aplica nada.
     */
    public record Pole(UUID id, String code, BigDecimal kp, boolean enabled, boolean anchorage, boolean portal, int cantilevers,
                       TrackMapLayout.State state, Map<WorkStage, Part> parts, List<Cantilever> cantileverParts, boolean rigid) {
    }

    /**
     * Una de las mensulas de un poste, con lo suyo: un poste de seccionamiento lleva dos y uno de aguja hasta tres, y
     * cada una se monta y se repasa por separado. Van en el orden en que se dibujan.
     */
    public record Cantilever(UUID id, String code, boolean enabled, Part part) {
    }

    /**
     * El vano entre el poste {@code index} y el siguiente. {@code state} es el del tendido de los cantones de
     * catenaria que lo cubren, y nulo si no lo cubre ninguno: todavia no hay canton dado de alta ahi. {@code system}
     * dice que catenaria es (flexible, tranviaria o rigida), para dibujarla como es; un feeder o un retorno no cuentan.
     */
    public record Span(int index, BigDecimal lengthM, TrackMapLayout.State state, List<String> wireRuns, WireSystem system) {
    }

    /** Un seccionador o un aislador. {@code poleId}, el poste en el que esta; sin el, va por su kp. */
    public record Device(UUID id, WorkElementType type, String code, BigDecimal kp, BigDecimal position, UUID poleId, boolean enabled,
                         Part part) {
    }

    /**
     * Un canton. {@code lane} es su carril: dos que se solapan van en carriles distintos. {@code ratio} pondera
     * sus actividades por su peso, y {@code segments} dice por donde va lo tendido.
     */
    public record WireRun(UUID id, String code, BigDecimal startKp, BigDecimal endKp, BigDecimal lengthM, BigDecimal startPosition,
                          BigDecimal endPosition, int lane, boolean enabled, BigDecimal ratio, TrackMapLayout.State state,
                          List<WireActivity> activities, List<Segment> segments, WireSystem system) {
    }

    /**
     * Un trozo de un canton con algo tendido, por donde va: {@code DONE} si todas las actividades de tendido lo
     * tienen contado, {@code IN_PROGRESS} si solo algunas o si esta en un borrador. Lo que no tiene nada no sale.
     * {@code assumed} dice que algo de lo suyo se registro sin decir entre que KP y se supone tendido desde el
     * inicio del canton.
     */
    public record Segment(BigDecimal fromKp, BigDecimal toKp, BigDecimal startPosition, BigDecimal endPosition,
                          TrackMapLayout.State state, boolean assumed) {
    }

    /** Una actividad de tendido sobre un canton: los metros que cuentan, los de un borrador y su fraccion. */
    public record WireActivity(String code, String name, BigDecimal done, BigDecimal draft, BigDecimal ratio, TrackMapLayout.State state) {
    }
}
