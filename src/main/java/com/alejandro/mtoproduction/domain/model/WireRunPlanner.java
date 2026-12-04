package com.alejandro.mtoproduction.domain.model;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * La propuesta de cantones de una via, a partir de los perfiles donde se ancla la catenaria. Sigue el diseno
 * del OCS (System Description, 7.6.1 y 7.9):
 *
 * <ul>
 *   <li>Un canton va de un anclaje de sustentador e hilo de contacto al siguiente: compensado con contrapesos
 *       ({@code CP+AnMC}, {@code CP/TX-P}, {@code CP/Tunnel}...), a punto fijo ({@code FP+AnMC}, {@code FP/Tunnel})
 *       o solo de hilo de contacto ({@code An1CW}). Los anclajes de feeder y de retorno ({@code AnFW},
 *       {@code AnRW}) y los seccionamientos ({@code IO}) no delimitan un canton.</li>
 *   <li>Dos cantones consecutivos <b>se solapan</b>: el que empieza se ancla unos vanos antes de donde se ancla
 *       el que acaba. Por eso los anclajes vienen de dos en dos, a menos de {@link #OVERLAP_MAX_M} metros, y el
 *       canton va del primero de una pareja al segundo de la siguiente.</li>
 *   <li>Un canton no pasa de {@link #MAX_TENSION_LENGTH_M} metros en via general (1.000 en tunel): el que sale
 *       mas largo se propone igual, con su aviso.</li>
 * </ul>
 *
 * <p>Es una propuesta para revisar. En una estacion los anclajes se encadenan a menos distancia que un
 * solape y no se sabe emparejarlos: esos cantones se dan de alta a mano. La longitud es la distancia entre
 * los dos kp, que el hilo real corrige.</p>
 */
public final class WireRunPlanner {

    /** Lo mas que separa los dos anclajes de un solape (de tres a cinco vanos). Mas lejos, es otro solape. */
    public static final BigDecimal OVERLAP_MAX_M = new BigDecimal("300");
    /** La longitud maxima de un canton en via general, de anclaje a anclaje. */
    public static final BigDecimal MAX_TENSION_LENGTH_M = new BigDecimal("1400");
    static final String TOO_LONG = "Supera los 1.400 m de longitud máxima de cantón del diseño (1.000 m en túnel): "
            + "puede faltar un anclaje intermedio";

    private static final Pattern CONTACT_WIRE_ANCHOR = Pattern.compile("an\\d*cw");

    private WireRunPlanner() {
    }

    /** Un perfil con anclaje: su codigo y su kp, en metros. */
    public record AnchorPoint(String code, BigDecimal kp) {
    }

    /** Un canton propuesto, entre dos anclajes. {@code warning}, si el diseno no lo admite tal cual. */
    public record PlannedRun(String code, BigDecimal startKp, BigDecimal endKp, BigDecimal lengthM, String startProfile, String endProfile,
                             String warning) {
    }

    /**
     * Si entre los codigos de anclaje de un perfil (separados por comas) hay uno de sustentador e hilo de
     * contacto, que es lo que delimita un canton.
     */
    public static boolean isCatenaryTermination(String anchorageCodes) {
        if (anchorageCodes == null) {
            return false;
        }
        for (String raw : anchorageCodes.split("[,|]")) {
            String code = raw.trim().toLowerCase(Locale.ROOT);
            if (code.startsWith("cp") || code.startsWith("fp") || CONTACT_WIRE_ANCHOR.matcher(code).lookingAt()) {
                return true;
            }
        }
        return false;
    }

    /**
     * @param anchors los perfiles donde se ancla la catenaria; los que no tienen kp no cuentan
     * @return los cantones entre cada dos solapes consecutivos, del kp menor al mayor, numerados {@code C-01}...
     */
    public static List<PlannedRun> plan(List<AnchorPoint> anchors) {
        List<AnchorPoint> located = anchors.stream().filter(anchor -> anchor.kp() != null)
                .sorted(Comparator.comparing(AnchorPoint::kp)).toList();
        List<List<AnchorPoint>> overlaps = new ArrayList<>();
        for (AnchorPoint anchor : located) {
            List<AnchorPoint> last = overlaps.isEmpty() ? null : overlaps.getLast();
            if (last != null && anchor.kp().subtract(last.getLast().kp()).compareTo(OVERLAP_MAX_M) <= 0) {
                last.add(anchor);
            } else {
                overlaps.add(new ArrayList<>(List.of(anchor)));
            }
        }
        List<PlannedRun> runs = new ArrayList<>();
        if (overlaps.size() == 1) {
            // Todos los anclajes a menos de un solape: una via corta, con un solo canton de punta a punta.
            add(runs, located.getFirst(), located.getLast());
            return runs;
        }
        for (int index = 1; index < overlaps.size(); index++) {
            List<AnchorPoint> from = overlaps.get(index - 1);
            List<AnchorPoint> to = overlaps.get(index);
            // El canton que sale de un solape se ancla en su penultimo perfil, y acaba en el segundo del siguiente.
            add(runs, from.get(Math.max(0, from.size() - 2)), to.get(Math.min(1, to.size() - 1)));
        }
        return runs;
    }

    private static void add(List<PlannedRun> runs, AnchorPoint start, AnchorPoint end) {
        BigDecimal length = end.kp().subtract(start.kp());
        if (length.signum() <= 0) {
            return;
        }
        runs.add(new PlannedRun("C-%02d".formatted(runs.size() + 1), start.kp(), end.kp(), length, start.code(), end.code(),
                length.compareTo(MAX_TENSION_LENGTH_M) > 0 ? TOO_LONG : null));
    }
}
