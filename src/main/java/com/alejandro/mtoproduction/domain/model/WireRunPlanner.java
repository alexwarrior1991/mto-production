package com.alejandro.mtoproduction.domain.model;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/**
 * La propuesta de cantones de una via: un canton va de un anclaje al siguiente, asi que entre cada dos
 * perfiles con anclaje consecutivos, en el orden fisico de la via, hay uno. Es una propuesta para revisar:
 * el dato de diseno (la longitud de cada canton) no esta en ningun servicio, y la longitud que sale de aqui
 * es la distancia entre los dos kp, que el hilo real corrige.
 */
public final class WireRunPlanner {

    private WireRunPlanner() {
    }

    /** Un perfil con anclaje: su codigo y su kp, en metros. */
    public record AnchorPoint(String code, BigDecimal kp) {
    }

    /** Un canton propuesto, entre dos anclajes. */
    public record PlannedRun(String code, BigDecimal startKp, BigDecimal endKp, BigDecimal lengthM, String startProfile, String endProfile) {
    }

    /**
     * @param anchors los perfiles con anclaje de la via, en su orden fisico; los que no tienen kp no cuentan
     * @return un canton por cada dos anclajes consecutivos a distinto kp, numerados {@code C-01}, {@code C-02}...
     */
    public static List<PlannedRun> plan(List<AnchorPoint> anchors) {
        List<AnchorPoint> located = anchors.stream().filter(anchor -> anchor.kp() != null).toList();
        List<PlannedRun> runs = new ArrayList<>();
        for (int index = 1; index < located.size(); index++) {
            AnchorPoint from = located.get(index - 1);
            AnchorPoint to = located.get(index);
            // El orden fisico no siempre es el del kp (una via que se recorre al reves): el canton va del menor al mayor.
            boolean ascending = from.kp().compareTo(to.kp()) <= 0;
            AnchorPoint start = ascending ? from : to;
            AnchorPoint end = ascending ? to : from;
            BigDecimal length = end.kp().subtract(start.kp());
            if (length.signum() == 0) {
                continue;
            }
            runs.add(new PlannedRun("C-%02d".formatted(runs.size() + 1), start.kp(), end.kp(), length, start.code(), end.code()));
        }
        return runs;
    }
}
