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
 * <p>En una via de metro, con tramos de catenaria rigida ({@link #planTrack}): la via se parte donde cambia el
 * sistema; un canton de rigida va de un solape ({@code OVERLAP}) al siguiente, sin emparejar nada porque el carril
 * conductor no se compensa, y el primero y el ultimo llegan a los extremos del tramo (la transicion). En los tramos
 * con poste los cantones salen de sus anclajes como siempre, y el que da a un tramo de rigida llega hasta el.</p>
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

    /**
     * Un canton propuesto, entre dos anclajes. {@code warning}, si el diseno no lo admite tal cual; {@code rigid}, si
     * es de catenaria rigida.
     */
    public record PlannedRun(String code, BigDecimal startKp, BigDecimal endKp, BigDecimal lengthM, String startProfile, String endProfile,
                             String warning, boolean rigid) {

        public PlannedRun(String code, BigDecimal startKp, BigDecimal endKp, BigDecimal lengthM, String startProfile, String endProfile,
                          String warning) {
            this(code, startKp, endKp, lengthM, startProfile, endProfile, warning, false);
        }
    }

    /**
     * Un apoyo de la via para {@link #planTrack}. {@code rigid}: si es un soporte de catenaria rigida, o nulo si no
     * se sabe (no dice su tipo de soporte), y entonces es del sistema del anterior.
     */
    public record Support(String code, BigDecimal kp, Boolean rigid, boolean catenaryAnchor, boolean overlap) {
    }

    /** Si entre los codigos de seccionamiento de un perfil esta el solape entre dos cantones ({@code OVERLAP}). */
    public static boolean isOverlap(String sectioningCodes) {
        if (sectioningCodes == null) {
            return false;
        }
        for (String raw : sectioningCodes.split("[,|]")) {
            if ("overlap".equals(raw.trim().toLowerCase(Locale.ROOT))) {
                return true;
            }
        }
        return false;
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
        List<List<AnchorPoint>> overlaps = overlaps(located);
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

    /**
     * Los cantones de una via que puede tener tramos de catenaria rigida. Sin ninguno, lo mismo que {@link #plan} con
     * sus anclajes de catenaria.
     *
     * @param supports todos los apoyos de la via; los que no tienen kp no cuentan
     * @return los cantones del kp menor al mayor, numerados {@code C-01}...; los de rigida, marcados
     */
    public static List<PlannedRun> planTrack(List<Support> supports) {
        List<Support> located = supports.stream().filter(support -> support.kp() != null)
                .sorted(Comparator.comparing(Support::kp)).toList();
        boolean[] rigid = systems(located);
        boolean anyRigid = false;
        for (boolean value : rigid) {
            anyRigid |= value;
        }
        if (!anyRigid) {
            return plan(located.stream().filter(Support::catenaryAnchor).map(WireRunPlanner::anchor).toList());
        }
        List<PlannedRun> runs = new ArrayList<>();
        int from = 0;
        while (from < located.size()) {
            int to = from;
            while (to + 1 < located.size() && rigid[to + 1] == rigid[from]) {
                to++;
            }
            List<Support> stretch = located.subList(from, to + 1);
            if (rigid[from]) {
                planRigid(runs, stretch);
            } else {
                planBetweenRigid(runs, stretch, from > 0, to + 1 < located.size());
            }
            from = to + 1;
        }
        List<PlannedRun> ordered = runs.stream().sorted(Comparator.comparing(PlannedRun::startKp)).toList();
        List<PlannedRun> numbered = new ArrayList<>();
        for (PlannedRun run : ordered) {
            numbered.add(new PlannedRun("C-%02d".formatted(numbered.size() + 1), run.startKp(), run.endKp(), run.lengthM(), run.startProfile(),
                    run.endProfile(), run.warning(), run.rigid()));
        }
        return numbered;
    }

    /** El sistema de cada apoyo: el que no lo dice es del anterior; los primeros, del primero que lo diga. */
    private static boolean[] systems(List<Support> located) {
        boolean[] rigid = new boolean[located.size()];
        Boolean first = located.stream().map(Support::rigid).filter(java.util.Objects::nonNull).findFirst().orElse(false);
        boolean current = first;
        for (int index = 0; index < located.size(); index++) {
            if (located.get(index).rigid() != null) {
                current = located.get(index).rigid();
            }
            rigid[index] = current;
        }
        return rigid;
    }

    /** Un tramo de rigida: de su primer soporte a su primer solape, de solape a solape, y del ultimo a su ultimo soporte. */
    private static void planRigid(List<PlannedRun> runs, List<Support> stretch) {
        Support start = stretch.getFirst();
        for (Support support : stretch.subList(1, stretch.size())) {
            boolean last = support == stretch.getLast();
            if ((last || support.overlap()) && support.kp().compareTo(start.kp()) > 0) {
                runs.add(new PlannedRun(null, start.kp(), support.kp(), support.kp().subtract(start.kp()), start.code(), support.code(), null, true));
                start = support;
            }
        }
    }

    /**
     * Un tramo con poste junto a uno de rigida: sus cantones entre anclajes, como siempre, y ademas el que llega
     * desde la transicion hasta el primer solape y el que sale del ultimo hasta la otra. Sin anclajes, uno de punta
     * a punta.
     */
    private static void planBetweenRigid(List<PlannedRun> runs, List<Support> stretch, boolean rigidBefore, boolean rigidAfter) {
        AnchorPoint first = anchor(stretch.getFirst());
        AnchorPoint last = anchor(stretch.getLast());
        List<List<AnchorPoint>> overlaps = overlaps(stretch.stream().filter(Support::catenaryAnchor).map(WireRunPlanner::anchor).toList());
        List<PlannedRun> own = new ArrayList<>();
        if (overlaps.isEmpty()) {
            add(own, first, last);
        } else {
            if (rigidBefore) {
                List<AnchorPoint> to = overlaps.getFirst();
                add(own, first, to.get(Math.min(1, to.size() - 1)));
            }
            for (int index = 1; index < overlaps.size(); index++) {
                List<AnchorPoint> from = overlaps.get(index - 1);
                List<AnchorPoint> to = overlaps.get(index);
                add(own, from.get(Math.max(0, from.size() - 2)), to.get(Math.min(1, to.size() - 1)));
            }
            if (rigidAfter) {
                List<AnchorPoint> from = overlaps.getLast();
                add(own, from.get(Math.max(0, from.size() - 2)), last);
            }
        }
        runs.addAll(own);
    }

    private static AnchorPoint anchor(Support support) {
        return new AnchorPoint(support.code(), support.kp());
    }

    /** Los anclajes, ya ordenados por kp, agrupados por solape: los que distan menos de {@link #OVERLAP_MAX_M}. */
    private static List<List<AnchorPoint>> overlaps(List<AnchorPoint> located) {
        List<List<AnchorPoint>> overlaps = new ArrayList<>();
        for (AnchorPoint anchor : located) {
            List<AnchorPoint> last = overlaps.isEmpty() ? null : overlaps.getLast();
            if (last != null && anchor.kp().subtract(last.getLast().kp()).compareTo(OVERLAP_MAX_M) <= 0) {
                last.add(anchor);
            } else {
                overlaps.add(new ArrayList<>(List.of(anchor)));
            }
        }
        return overlaps;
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
