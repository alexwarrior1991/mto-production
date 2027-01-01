package com.alejandro.mtoproduction.application.service.impl;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.Normalizer;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Arrays;
import java.util.Locale;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Como se escribe lo que cualquier informe repite: el nombre del fichero, un porcentaje, un periodo. Los informes van en
 * ingles, asi que las etiquetas son constantes y no hay {@code MessageSource}: un paquete de recursos con un solo idioma
 * seria maquinaria sin segundo caso.
 */
final class ReportLayouts {

    /** Lo que sobrevive en un nombre de fichero en Windows, en una cabecera HTTP y en una terminal. */
    private static final Pattern UNSAFE_IN_FILE_NAME = Pattern.compile("[^A-Za-z0-9._]+");

    private static final Pattern REPEATED_SEPARATOR = Pattern.compile("-{2,}");
    private static final Pattern COMBINING_MARK = Pattern.compile("\\p{M}+");
    // Escapado y no literal: es dato que acaba en el fichero del cliente, no un comentario, y asi
    // no depende de con que codificacion se lea este .java.
    private static final String SUBTITLE_SEPARATOR = " \u00b7 ";

    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private ReportLayouts() {
    }

    /**
     * Nombre del fichero sin extension: {@code <informe>-<fecha>-<ambito>}.
     *
     * <p>La fecha va en segundo lugar y en ISO para que una carpeta con los partes de un mes se
     * ordene sola por nombre. Todo el nombre es ASCII por construccion, que es lo que permite que la
     * cabecera {@code Content-Disposition} lleve {@code filename=} a secas, sin la forma codificada
     * de la RFC 5987 que algunos clientes entienden peor.</p>
     */
    static String fileBaseName(String report, String... parts) {
        StringBuilder name = new StringBuilder(sanitize(report));
        for (String part : parts) {
            String cleaned = sanitize(part);
            if (!cleaned.isEmpty()) {
                name.append('-').append(cleaned);
            }
        }
        return name.toString();
    }

    /** Alcance del informe para el subtitulo: lo que hay, separado, sin huecos de lo que falta. */
    static String subtitle(String... parts) {
        return Arrays.stream(parts)
                .filter(part -> part != null && !part.isBlank())
                .map(String::trim)
                .collect(Collectors.joining(SUBTITLE_SEPARATOR));
    }

    /** Una proporcion como se lee en una frase, sin decimales; una raya si no hay de que. */
    static String percent(BigDecimal ratio) {
        return ratio == null ? "-" : ratio.movePointRight(2).setScale(0, RoundingMode.HALF_UP) + "%";
    }

    static String decimal(BigDecimal value, int scale) {
        return value.setScale(scale, RoundingMode.HALF_UP).toPlainString();
    }

    /** Un entero con los miles separados, para lo que se lee de un vistazo. */
    static String grouped(BigDecimal value) {
        return String.format(Locale.ENGLISH, "%,d", value.setScale(0, RoundingMode.HALF_UP).longValueExact());
    }

    static String day(LocalDate day) {
        return DAY.format(day);
    }

    static String period(LocalDate from, LocalDate to) {
        return day(from) + " - " + day(to);
    }

    private static String sanitize(String raw) {
        if (raw == null) {
            return "";
        }
        // Los acentos se descomponen y se tiran: un nombre de fichero con 'ó' viaja mal por una
        // cabecera HTTP y peor por un recurso compartido de Windows.
        String ascii = COMBINING_MARK.matcher(Normalizer.normalize(raw.trim(), Normalizer.Form.NFD)).replaceAll("");
        String separated = UNSAFE_IN_FILE_NAME.matcher(ascii).replaceAll("-");
        String collapsed = REPEATED_SEPARATOR.matcher(separated).replaceAll("-");
        int start = collapsed.startsWith("-") ? 1 : 0;
        int end = collapsed.length() - (collapsed.endsWith("-") && collapsed.length() > start ? 1 : 0);
        return start >= end ? "" : collapsed.substring(start, end);
    }
}
