INSERT INTO inventory_resource(code, name, kind, stock, active) VALUES
('room-a', 'Salle démo A', 'ROOM', 1, TRUE),
('room-b', 'Salle démo B', 'ROOM', 1, TRUE),
('room-c', 'Salle démo C', 'ROOM', 1, FALSE),
('field-1', 'Terrain démo', 'FIELD', 1, TRUE),
('microphones', 'Micros démo', 'EQUIPMENT', 3, TRUE),
('projectors', 'Projecteurs démo', 'EQUIPMENT', 2, TRUE);

-- The UTC range covers the illustrated local slot under either +00 or +01 tzdata.
INSERT INTO inventory_occupancy(resource_code, starts_at, ends_at, units, source) VALUES
('room-a', '2026-12-16T09:00:00Z', '2026-12-16T12:00:00Z', 1, 'EXTERNAL'),
('microphones', '2026-12-16T09:00:00Z', '2026-12-16T12:00:00Z', 2, 'EXTERNAL');
