package com.alejandro.mtoproduction.infrastructure.persistence.entity;

/** Que hacia una persona en un parte, respecto al equipo del parte. */
public enum ReportPersonRole {
    LEADER,
    LINEMAN,
    /** Alguien de otro equipo de construccion que vino a reforzar ese dia. */
    REINFORCEMENT
}
