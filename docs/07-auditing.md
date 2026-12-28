# Auditoría

Dos capas, como en los hermanos. Las columnas `created_at`/`updated_at`/`created_by`/`updated_by` (auditoría
de Spring Data JPA) dicen quién tocó una fila la última vez; Hibernate Envers guarda el historial. Las dos
resuelven el actor con `AuditActorResolver`.

Cada revisión (`audit_revision`) guarda además de dónde vino la escritura (`HTTP`, `MESSAGING` o `SYSTEM`),
el `X-Correlation-Id` de la petición o el id del mensaje, y la petición.

## Qué se audita

`@Audited` va en cada entidad, **nunca** en `AuditableEntity`. Se auditan las entidades que se escriben por
la API (el parte diario, sus personas, sus vehículos y sus líneas, el cantón, la actividad, el objetivo), cada una con su gemela `_aud` y
su índice `(id, rev)`.

No se auditan, a propósito:

- lo que solo escribe SQL nativo, que Envers no ve: `inbox_message`, `outbox_message`, y las fotos de otros
  servicios (`work_element`, `production_team`, `fleet_vehicle`);
- el avance puesto a mano, que también es SQL nativo (marcar un paquete entero son miles de filas): sus líneas de
  `progress_entry` no dejan revisión, y su rastro es su marca (`progress_marking`), que dice qué se marcó, quién y
  cuándo, y quién y cuándo la deshizo;
- lo que ya es su propio historial.

`JpaEntityModelTest` vigila el reparto. El historial se lee en `GET /<recurso>/{id}/revisions`.
