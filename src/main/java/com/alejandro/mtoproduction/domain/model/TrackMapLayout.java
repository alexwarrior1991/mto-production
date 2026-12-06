package com.alejandro.mtoproduction.domain.model;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;

/**
 * Las cuentas del mapa de una via, que se hacen aqui para que las dos aplicaciones solo dibujen: donde cae un
 * kp entre los postes, en que carril va cada canton para no pisarse con el que solapa, y como esta algo a
 * partir de lo hecho.
 *
 * <p>El eje del mapa son los postes a distancia uniforme, en su orden fisico: el poste {@code i} esta en la
 * posicion {@code i}, y un kp entre dos postes, en la fraccion que le toca entre ellos. Un kp de antes del
 * primero o de despues del ultimo se queda a medio vano de el, del lado que dice el sentido de la kilometracion.</p>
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
        // Fuera de todos los vanos: a medio vano del extremo de su lado. El lado lo dice el sentido de la
        // kilometracion (del primer poste al ultimo); con un solo poste, o todos en el mismo kp, lo mayor va detras.
        int direction = poleKps.get(last).compareTo(poleKps.get(first));
        boolean beforeFirst = direction >= 0 ? kp.compareTo(poleKps.get(first)) < 0 : kp.compareTo(poleKps.get(first)) > 0;
        BigDecimal position = beforeFirst
                ? BigDecimal.valueOf(first).subtract(OVERHANG)
                : BigDecimal.valueOf(last).add(OVERHANG);
        return position.setScale(SCALE, RoundingMode.HALF_UP);
    }

    /**
     * El carril de cada tramo, para que dos que se solapan no se dibujen uno encima de otro: el primero libre.
     * Dos tramos que solo se tocan en un extremo comparten carril.
     *
     * @param spans cada tramo como {@code [desde, hasta]}, en cualquier orden; uno sin posicion va al carril 0
     * @return el carril de cada tramo, en el orden en que llegaron
     */
    public static List<Integer> lanes(List<BigDecimal[]> spans) {
        Integer[] lanes = new Integer[spans.size()];
        // Se reparten de izquierda a derecha sobre el eje, vengan en el orden que vengan: en una via kilometrada
        // hacia atras los tramos llegan por su kp, que es el orden contrario.
        List<Integer> order = new ArrayList<>();
        for (int index = 0; index < spans.size(); index++) {
            if (spans.get(index)[0] == null || spans.get(index)[1] == null) {
                lanes[index] = 0;
            } else {
                order.add(index);
            }
        }
        order.sort(Comparator.comparing((Integer index) -> spans.get(index)[0].min(spans.get(index)[1])));
        List<BigDecimal> ends = new ArrayList<>();
        for (int index : order) {
            BigDecimal from = spans.get(index)[0].min(spans.get(index)[1]);
            BigDecimal to = spans.get(index)[0].max(spans.get(index)[1]);
            int lane = 0;
            while (lane < ends.size() && ends.get(lane).compareTo(from) > 0) {
                lane++;
            }
            if (lane == ends.size()) {
                ends.add(to);
            } else {
                ends.set(lane, to);
            }
            lanes[index] = lane;
        }
        return List.of(lanes);
    }

    /**
     * Si unos tramos de kp, juntos, cubren entero el que va de {@code low} a {@code high}. Los tramos llegan en
     * cualquier orden y en cualquier sentido; dos que se tocan o se solapan cuentan como uno.
     */
    public static boolean covers(List<BigDecimal[]> stretches, BigDecimal low, BigDecimal high) {
        List<BigDecimal[]> sorted = stretches.stream()
                .map(stretch -> new BigDecimal[]{stretch[0].min(stretch[1]), stretch[0].max(stretch[1])})
                .sorted(Comparator.comparing((BigDecimal[] stretch) -> stretch[0]))
                .toList();
        BigDecimal reached = low;
        for (BigDecimal[] stretch : sorted) {
            if (stretch[0].compareTo(reached) > 0) {
                break;
            }
            reached = reached.max(stretch[1]);
        }
        return reached.compareTo(high) >= 0;
    }

    /** Si alguno de los tramos pisa, en algo mas que un punto, el que va de {@code low} a {@code high}. */
    public static boolean overlaps(List<BigDecimal[]> stretches, BigDecimal low, BigDecimal high) {
        return stretches.stream().anyMatch(stretch -> stretch[0].min(stretch[1]).compareTo(high) < 0
                && stretch[0].max(stretch[1]).compareTo(low) > 0);
    }

    private static boolean between(BigDecimal one, BigDecimal other, BigDecimal value) {
        return value.compareTo(one.min(other)) > 0 && value.compareTo(one.max(other)) < 0;
    }
}
