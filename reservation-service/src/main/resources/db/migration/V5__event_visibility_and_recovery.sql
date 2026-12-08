ALTER TABLE campus_event ADD COLUMN public_hidden BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE campus_request ADD COLUMN last_attempt_at TIMESTAMP WITH TIME ZONE;
CREATE INDEX campus_request_recovery ON campus_request(status,last_attempt_at,id);
INSERT INTO campus_request_history(request_id,actor,action,note)
SELECT q.id,'system-recovery',CASE WHEN q.status='CONFIRMED' THEN 'CANCELLING' ELSE 'WITHDRAWN' END,''
FROM campus_request q JOIN campus_event e ON e.id=q.event_id
WHERE e.status IN ('CANCELLED','REJECTED') AND q.status IN ('CONFIRMED','SUBMITTED','CORRECTION','TRANSMITTED','CONFLICT');
UPDATE campus_request SET status='CANCELLING',operation_id=CONCAT('terminal-cancel-',id),note=''
WHERE status='CONFIRMED' AND event_id IN (SELECT id FROM campus_event WHERE status IN ('CANCELLED','REJECTED'));
UPDATE campus_request SET status='WITHDRAWN',operation_id=NULL,note=''
WHERE status IN ('SUBMITTED','CORRECTION','TRANSMITTED','CONFLICT') AND event_id IN (SELECT id FROM campus_event WHERE status IN ('CANCELLED','REJECTED'));
INSERT INTO campus_event_history(event_id,actor,action)
SELECT e.id,'system-recovery','CANCELLED' FROM campus_event e JOIN campus_request q ON q.event_id=e.id
WHERE e.status='PUBLISHED' AND q.status IN ('CANCELLING','CANCELLED');
UPDATE campus_event SET status='CANCELLED' WHERE status='PUBLISHED' AND id IN (SELECT event_id FROM campus_request WHERE status IN ('CANCELLING','CANCELLED'));
