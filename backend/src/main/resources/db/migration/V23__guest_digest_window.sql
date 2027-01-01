ALTER TABLE push_device ADD COLUMN awaiting_first_digest boolean NOT NULL DEFAULT true;

-- V22 cutoffs (including empty digests) were always minute-aligned.
-- A retained session end at that exact minute may instead be a logout.
UPDATE push_device d SET awaiting_first_digest=false
WHERE d.sid IS NULL AND d.last_cutoff=date_trunc('minute',d.last_cutoff)
  AND (EXISTS (SELECT FROM delivery WHERE device_id=d.id AND digest_date IS NOT NULL AND due_at=d.last_cutoff)
       OR NOT EXISTS (SELECT FROM login_session WHERE least(expires_at,revoked_at)=d.last_cutoff));
