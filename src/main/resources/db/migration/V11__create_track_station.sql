-- Las estaciones por las que pasa una via, todas: el evento de un perfil trae las de su via (track.stationIds) y
-- hasta ahora solo se guardaba la primera (work_element.station_id), asi que el mapa de una estacion no ensenaba
-- una via que la tuviera en segundo lugar. La escribe el manejador de perfiles con lo que dice cada evento
-- aplicado, y solo se lee para saber que vias pasan por una estacion.
--
-- Lo que ya hay parte de lo que se sabia, la primera estacion de cada via: las demas llegan con el siguiente
-- evento de un perfil de la via (o republicando los perfiles en mto-configuration).

CREATE TABLE track_station (
    track_id bigint NOT NULL,
    station_id bigint NOT NULL,
    PRIMARY KEY (track_id, station_id)
);

CREATE INDEX idx_track_station_station_id ON track_station (station_id);

INSERT INTO track_station (track_id, station_id)
SELECT DISTINCT track_id, station_id
FROM work_element
WHERE type = 'PROFILE' AND track_id IS NOT NULL AND station_id IS NOT NULL
ON CONFLICT DO NOTHING;
