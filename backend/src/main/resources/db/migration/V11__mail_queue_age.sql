ALTER TABLE mail_job ADD COLUMN queued_at timestamptz NOT NULL DEFAULT now();
UPDATE mail_job SET queued_at=least(next_try_at,queued_at) WHERE state IN ('QUEUED','RETRY','LEASED');
