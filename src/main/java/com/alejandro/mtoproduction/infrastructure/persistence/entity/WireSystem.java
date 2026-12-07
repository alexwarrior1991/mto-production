package com.alejandro.mtoproduction.infrastructure.persistence.entity;

/**
 * Lo que se tiende en un tramo ({@code wire_run}): de ello depende que actividades de tendido le aplican. Una
 * catenaria flexible lleva sustentador, hilo de contacto y pendolas; una tranviaria, solo hilo de contacto; una
 * rigida, barras de carril conductor con el hilo dentro. El feeder y el cable de retorno que no siguen los
 * cantones (en el metro van por tramos propios) son tramos de su sistema.
 */
public enum WireSystem {
    FLEXIBLE,
    TRAMWAY,
    RIGID,
    FEEDER,
    RETURN;

    /** Si es catenaria (lo que cuelga sobre la via y dibuja el vano del mapa), y no un cable que la acompana. */
    public boolean isCatenary() {
        return this == FLEXIBLE || this == TRAMWAY || this == RIGID;
    }
}
