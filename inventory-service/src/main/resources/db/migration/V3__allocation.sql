ALTER TABLE inventory_occupancy ADD COLUMN request_key VARCHAR(80);
CREATE INDEX inventory_occupancy_request ON inventory_occupancy(request_key);
CREATE TABLE inventory_allocation_lock (id INTEGER PRIMARY KEY);
INSERT INTO inventory_allocation_lock(id) VALUES (1);
CREATE TABLE inventory_operation (
 operation_id VARCHAR(80) PRIMARY KEY, fingerprint VARCHAR(64) NOT NULL,
 result VARCHAR(20) NOT NULL CHECK (result IN ('SUCCESS','CONFLICT'))
);
CREATE TABLE inventory_allocation (
 request_key VARCHAR(80) PRIMARY KEY, state VARCHAR(20) NOT NULL CHECK (state IN ('ACTIVE','CANCELLED'))
);
