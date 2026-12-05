package com.alejandro.mtoproduction.domain.model;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

/**
 * Las cuentas del mapa de una via, que se hacen aqui para que las dos aplicaciones solo dibujen: donde cae un
 * kp entre los postes, en que carril va cada canton para no pisarse con el que solapa, y como esta algo a
 * partir de lo hecho.
 *
 * <p>El eje del mapa son los postes a distancia uniforme, en su orden fisico: el poste {@code i} esta en la
 * posicion {@code i}, y un kp entre dos postes, en la fraccion que le toca entre ellos. Un kp de antes del
 * primero o de despues del ultimo se queda a medio vano de el.</p>
 */
public final class TrackMapLayout {

    /** Lo que sobresale del primer y del ultimo poste lo que no cae entre dos: medio vano. */
    public static final BigDecimal OVERHANG = new BigDecimal("0.5");

    private static final int SCALE = 3;

    private TrackMapLayout() {
    }

    /** Como esta algo: hecho del todo, empezado (algo cuenta, o esta en un borrador) o sin empezar. */
    public enum State {
        DONE,
        IN_PROGRESS,
        PENDING
    }

    /** @param started si hay algo registrado, cuente ya o este en un borrador */
    public static State state(boolean complete, boolean started) {
        if (complete) {
            return State.DONE;
        }
        return started ? State.IN_PROGRESS : State.PENDING;
    }

    /** El peor de varios: todo hecho, nada empezado, o a medias. Nulo sin ninguno. */
    public static State worst(Collection<State> states) {
        if (states.isEmpty()) {
            return null;
        }
        if (states.stream().allMatch(State.DONE::equals)) {
            return State.DONE;
        }
        return states.stream().allMatch(State.PENDING::equals) ? State.PENDING : State.IN_PROGRESS;
    }

    /**
     * La posicion de un kp sobre el eje de los postes.
     *
     * @param poleKps los kp de los postes en su orden fisico; uno sin kp no delimita nada
     * @return nulo sin kp o sin ningun poste con kp
     */
    public static BigDecimal position(List<BigDecimal> poleKps, BigDecimal kp) {
        if (kp == null) {
            return null;
        }
        int first = -1;
        int last = -1;
        int previous = -1;
        for (int index = 0; index < poleKps.size(); index++) {
            BigDecimal current = poleKps.get(index);
            if (current == null) {
                continue;
            }
            if (current.compareTo(kp) == 0) {
                return BigDecimal.valueOf(index).setScale(SCALE, RoundingMode.HALF_UP);
            }
            if (previous >= 0 && between(poleKps.get(previous), current, kp)) {
                BigDecimal from = poleKps.get(previous);
                BigDecimal fraction = kp.subtract(from).divide(current.subtract(from), 6, RoundingMode.HALF_UP);
                return BigDecimal.valueOf(previous).add(fraction.multiply(BigDecimal.valueOf((long) index - previous)))
                        .setScale(SCALE, RoundingMode.HALF_UP);
            }
            if (first < 0) {
                first = index;
            }
            last = index;
            previous = index;
        }
        if (first < 0) {
            return null;
        }
        // Fuera de todos los vanos: junto al extremo que le queda mas cerca.
        BigDecimal toFirst = kp.subtract(poleKps.get(first)).abs();
        BigDecimal toLast = kp.subtract(poleKps.get(last)).abs();
        BigDecimal position = toFirst.compareTo(toLast) <= 0
                ? BigDecimal.valueOf(first).subtract(OVERHANG)
                : BigDecimal.valueOf(last).add(OVERHANG);
        return position.setScale(SCALE, RoundingMode.HALF_UP);
    }

    /**
     * El carril de cada tramo, para que dos que se solapan no se dibujen uno encima de otro: el primero libre.
     * Dos tramos que solo se tocan en un extremo comparten carril.
     *
     * @param spans cada tramo como {@code [desde, hasta]}, en el orden en que se dibujan; uno sin posicion va al carril 0
     */
    public static List<Integer> lanes(List<BigDecimal[]> spans) {
        List<BigDecimal> ends = new ArrayList<>();
        List<Integer> lanes = new ArrayList<>();
        for (BigDecimal[] span : spans) {
            if (span[0] == null || span[1] == null) {
                lanes.add(0);
                continue;
            }
            BigDecimal from = span[0].min(span[1]);
            BigDecimal to = span[0].max(span[1]);
            int lane = 0;
            while (lane < ends.size() && ends.get(lane).compareTo(from) > 0) {
                lane++;
            }
            if (lane == ends.size()) {
                ends.add(to);
            } else {
                ends.set(lane, to);
            }
            lanes.add(lane);
        }
        return lanes;
    }

    private static boolean between(BigDecimal one, BigDecimal other, BigDecimal value) {
        return value.compareTo(one.min(other)) > 0 && value.compareTo(one.max(other)) < 0;
    }
}
