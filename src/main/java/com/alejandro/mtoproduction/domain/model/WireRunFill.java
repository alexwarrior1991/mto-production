package com.alejandro.mtoproduction.domain.model;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;

/**
 * Lo que falta por marcar de una actividad en un canton, al ponerlo a mano: el canton entero o lo que cae de el
 * entre dos KP. Nunca pasa de su longitud, y lo ya registrado (en un parte, aunque sea un borrador, o a mano) no se
 * vuelve a contar.
 */
public final class WireRunFill {

    private static final int SCALE = 3;

    private WireRunFill() {
    }

    /** Un canton: entre que KP va y cuanto mide el hilo, que puede no ser la distancia entre ellos. */
    public record Run(BigDecimal startKp, BigDecimal endKp, BigDecimal lengthM) {
    }

    /** Lo ya registrado de la actividad: unos metros y, si se dijo, entre que KP (los dos o ninguno). */
    public record Recorded(BigDecimal metres, BigDecimal fromKp, BigDecimal toKp) {

        boolean located() {
            return fromKp != null && toKp != null;
        }
    }

    /** Un trozo por marcar. Sin KP, si no se sabe donde: algo de lo ya registrado no lo dice. */
    public record Piece(BigDecimal metres, BigDecimal fromKp, BigDecimal toKp) {
    }

    /**
     * @param from el KP desde el que se marca, o nulo (con {@code to}) para el canton entero
     * @return los trozos que faltan, en el orden del canton; ninguno si ya esta, o si el tramo pedido cae fuera
     */
    public static List<Piece> missing(Run run, List<Recorded> recorded, BigDecimal from, BigDecimal to) {
        BigDecimal left = run.lengthM().subtract(recorded.stream().map(Recorded::metres).reduce(BigDecimal.ZERO, BigDecimal::add));
        if (left.signum() <= 0) {
            return List.of();
        }
        BigDecimal low = run.startKp().min(run.endKp());
        BigDecimal high = run.startKp().max(run.endKp());
        BigDecimal wantedLow = from == null ? low : from.min(to).max(low);
        BigDecimal wantedHigh = from == null ? high : from.max(to).min(high);
        if (from != null && (wantedLow.compareTo(wantedHigh) > 0 || wantedLow.compareTo(wantedHigh) == 0 && low.compareTo(high) != 0)) {
            return List.of();
        }
        boolean whole = wantedLow.compareTo(low) == 0 && wantedHigh.compareTo(high) == 0;
        boolean allLocated = recorded.stream().allMatch(Recorded::located);
        if (whole && (!allLocated || low.compareTo(high) == 0)) {
            // Lo ya registrado no dice donde (o el canton no mide nada entre sus KP): lo que falta tampoco se sabe.
            return List.of(new Piece(left, null, null));
        }

        List<TrackMapLayout.Stretch> covered = TrackMapLayout.coverage(recorded.stream().filter(Recorded::located)
                .map(line -> new BigDecimal[]{line.fromKp(), line.toKp()}).toList(), BigDecimal.ZERO, low, high);
        List<BigDecimal[]> gaps = new ArrayList<>();
        BigDecimal cursor = wantedLow;
        for (TrackMapLayout.Stretch stretch : covered) {
            if (stretch.low().compareTo(cursor) > 0 && cursor.compareTo(wantedHigh) < 0) {
                gaps.add(new BigDecimal[]{cursor, stretch.low().min(wantedHigh)});
            }
            cursor = cursor.max(stretch.high());
        }
        if (cursor.compareTo(wantedHigh) < 0) {
            gaps.add(new BigDecimal[]{cursor, wantedHigh});
        }
        if (gaps.isEmpty()) {
            // Los tramos lo cubren entero y aun asi le faltan metros: solo se completan marcando el canton entero.
            return whole ? List.of(new Piece(left, null, null)) : List.of();
        }

        // Si con esto queda cubierto de punta a punta, el ultimo trozo se lleva lo que falte: ni un milimetro de
        // redondeo, ni una longitud que no es la distancia entre los KP, lo dejan sin llegar al 100 %.
        List<BigDecimal[]> after = new ArrayList<>(gaps);
        covered.forEach(stretch -> after.add(new BigDecimal[]{stretch.low(), stretch.high()}));
        boolean completes = allLocated && TrackMapLayout.covers(after, low, high);
        BigDecimal span = high.subtract(low);
        List<Piece> pieces = new ArrayList<>();
        for (int index = 0; index < gaps.size() && left.signum() > 0; index++) {
            BigDecimal[] gap = gaps.get(index);
            BigDecimal metres = completes && index == gaps.size() - 1 ? left
                    : gap[1].subtract(gap[0]).multiply(run.lengthM()).divide(span, SCALE, RoundingMode.HALF_UP).min(left);
            if (metres.signum() > 0) {
                pieces.add(new Piece(metres, gap[0], gap[1]));
                left = left.subtract(metres);
            }
        }
        return pieces;
    }
}
