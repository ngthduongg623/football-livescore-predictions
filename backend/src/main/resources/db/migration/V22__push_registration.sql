-- Keep an unverified subscription separate from the last confirmed one.
ALTER TABLE push_challenge
  ADD COLUMN endpoint text,
  ADD COLUMN p256dh bytea,
  ADD COLUMN auth bytea,
  ADD COLUMN guest_time time,
  ADD COLUMN sid uuid REFERENCES login_session ON DELETE CASCADE,
  ADD COLUMN dispatched boolean NOT NULL DEFAULT false;
ALTER TABLE delivery ADD COLUMN digest_body text, ADD COLUMN digest_start timestamptz;
ALTER TABLE push_device ADD COLUMN changed_at timestamptz NOT NULL DEFAULT now();
CREATE INDEX push_challenge_ready ON push_challenge(created_at) WHERE NOT dispatched;
CREATE INDEX finished_history ON football_event(fixture_id,confirmed_at) WHERE kind='FINISHED';
