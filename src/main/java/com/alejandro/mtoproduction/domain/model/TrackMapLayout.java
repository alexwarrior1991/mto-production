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

    /** Un tramo de kp ya ordenado ({@code low <= high}); {@code assumed}, si no lo dijo nadie y se supone. */
    public record Stretch(BigDecimal low, BigDecimal high, boolean assumed) {
    }

    /**
     * Lo que una actividad lleva tendido de un canton, por donde. Los tramos dichos van donde dicen, recortados al
     * canton y fundidos. Los metros que nadie situo (una linea sin tramo) se suponen tendidos desde el inicio del
     * canton hacia su final, llenando lo que los tramos dichos dejan libre: es como se tiende, y es lo unico que se
     * supone ({@code assumed}).
     *
     * @param located   los tramos dichos, {@code [desde, hasta]} en cualquier sentido
     * @param unlocated lo tendido sin situar, en unidades de kp
     * @param start     el kp donde empieza el canton
     * @param end       el kp donde acaba
     * @return los tramos cubiertos, sin solaparse y ordenados por kp
     */
    public static List<Stretch> coverage(List<BigDecimal[]> located, BigDecimal unlocated, BigDecimal start, BigDecimal end) {
        if (start == null || end == null) {
            return List.of();
        }
        BigDecimal length = end.subtract(start).abs();
        boolean forward = end.compareTo(start) >= 0;
        // Todo se cuenta como distancia al inicio del canton, de 0 a su longitud, y al final se vuelve a kp.
        List<BigDecimal[]> offsets = new ArrayList<>();
        for (BigDecimal[] stretch : located) {
            BigDecimal[] offset = {offsetOf(stretch[0], start, end, forward), offsetOf(stretch[1], start, end, forward)};
            // Uno que cae entero fuera del canton se queda en un punto de su borde: no cubre nada.
            if (offset[0].compareTo(offset[1]) != 0) {
                offsets.add(offset);
            }
        }
        offsets.replaceAll(offset -> new BigDecimal[]{offset[0].min(offset[1]), offset[0].max(offset[1])});
        offsets.sort(Comparator.comparing((BigDecimal[] offset) -> offset[0]));
        List<BigDecimal[]> merged = new ArrayList<>();
        for (BigDecimal[] offset : offsets) {
            if (!merged.isEmpty() && merged.getLast()[1].compareTo(offset[0]) >= 0) {
                merged.getLast()[1] = merged.getLast()[1].max(offset[1]);
            } else {
                merged.add(offset);
            }
        }
        List<Object[]> pieces = new ArrayList<>();
        BigDecimal left = unlocated == null ? BigDecimal.ZERO : unlocated.max(BigDecimal.ZERO);
        BigDecimal cursor = BigDecimal.ZERO;
        for (int index = 0; index <= merged.size(); index++) {
            BigDecimal gapEnd = index < merged.size() ? merged.get(index)[0] : length;
            if (left.signum() > 0 && gapEnd.compareTo(cursor) > 0) {
                BigDecimal filled = gapEnd.subtract(cursor).min(left);
                pieces.add(new Object[]{cursor, cursor.add(filled), true});
                left = left.subtract(filled);
            }
            if (index < merged.size()) {
                pieces.add(new Object[]{merged.get(index)[0], merged.get(index)[1], false});
                cursor = merged.get(index)[1];
            }
        }
        List<Stretch> stretches = new ArrayList<>();
        for (Object[] piece : pieces) {
            BigDecimal one = forward ? start.add((BigDecimal) piece[0]) : start.subtract((BigDecimal) piece[0]);
            BigDecimal other = forward ? start.add((BigDecimal) piece[1]) : start.subtract((BigDecimal) piece[1]);
            stretches.add(new Stretch(one.min(other), one.max(other), (boolean) piece[2]));
        }
        stretches.sort(Comparator.comparing(Stretch::low));
        return stretches;
    }

    /** La distancia de un kp al inicio del canton, recortada al canton: lo de antes es 0 y lo de despues, su longitud. */
    private static BigDecimal offsetOf(BigDecimal kp, BigDecimal start, BigDecimal end, boolean forward) {
        BigDecimal offset = forward ? kp.subtract(start) : start.subtract(kp);
        return offset.max(BigDecimal.ZERO).min(end.subtract(start).abs());
    }

    private static boolean between(BigDecimal one, BigDecimal other, BigDecimal value) {
        return value.compareTo(one.min(other)) > 0 && value.compareTo(one.max(other)) < 0;
    }
}
