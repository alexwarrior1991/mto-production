package com.alejandro.mtoproduction.infrastructure.persistence.entity;

/** Como va la salida de almacen de una linea de material. */
public enum MaterialSyncStatus {
    /** Aun no se ha pedido: el parte esta en borrador, o el almacen esta apagado en el despliegue. */
    PENDING,
    /** mto-stock hizo la salida. La linea ya no cambia: el material salio del almacen. */
    SYNCED,
    /** mto-stock no contesto. Reintentar tiene sentido. */
    FAILED,
    /** mto-stock dijo que no (sin existencias, un material o un almacen retirado), con su motivo. */
    REJECTED;

    public boolean isSynced() {
        return this == SYNCED;
    }
}
