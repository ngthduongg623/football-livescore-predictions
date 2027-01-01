CREATE TABLE push_device (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    device_token_hash bytea NOT NULL UNIQUE CHECK (octet_length(device_token_hash)>=32),
    endpoint text UNIQUE CHECK (endpoint LIKE 'https://%'),
    p256dh bytea,
    auth bytea,
    enabled boolean NOT NULL DEFAULT false,
    guest_time time CHECK (guest_time < time '24:00' AND extract(second from guest_time)=0),
    last_cutoff timestamptz,
    sid uuid REFERENCES login_session ON DELETE SET NULL,
    generation bigint NOT NULL DEFAULT 0 CHECK (generation>=0),
    CHECK (num_nonnulls(endpoint,p256dh,auth) IN (0,3)),
    CHECK (NOT enabled OR endpoint IS NOT NULL),
    UNIQUE (id,generation)
);
CREATE INDEX push_session ON push_device(sid) WHERE sid IS NOT NULL;
CREATE INDEX push_guest_time ON push_device(guest_time) WHERE enabled AND sid IS NULL;
CREATE TABLE push_challenge (
    device_id uuid PRIMARY KEY,
    generation bigint NOT NULL,
    challenge_hash bytea NOT NULL UNIQUE CHECK (octet_length(challenge_hash)>=32),
    created_at timestamptz NOT NULL DEFAULT now(),
    expires_at timestamptz NOT NULL DEFAULT now()+interval '60 seconds',
    consumed_at timestamptz,
    FOREIGN KEY (device_id,generation) REFERENCES push_device(id,generation) ON DELETE CASCADE,
    CHECK (expires_at=created_at+interval '60 seconds'),
    CHECK (consumed_at IS NULL OR (consumed_at>=created_at AND consumed_at<expires_at))
);
CREATE INDEX push_challenge_cleanup ON push_challenge(expires_at);

CREATE TABLE delivery (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    device_id uuid NOT NULL REFERENCES push_device ON DELETE CASCADE,
    generation bigint NOT NULL CHECK (generation>=0),
    event_id uuid REFERENCES football_event,
    digest_date date,
    inbox_id uuid,
    due_at timestamptz NOT NULL DEFAULT now(),
    deadline timestamptz NOT NULL DEFAULT now()+interval '60 seconds',
    attempt integer NOT NULL DEFAULT 0 CHECK (attempt>=0),
    lease_until timestamptz,
    status text NOT NULL DEFAULT 'PENDING' CHECK (status IN ('PENDING','SENDING','ACCEPTED','CANCELLED')),
    CHECK (deadline=due_at+interval '60 seconds'),
    CHECK (num_nonnulls(event_id,digest_date)=1 AND (event_id IS NULL)=(inbox_id IS NULL)),
    FOREIGN KEY (inbox_id,event_id) REFERENCES inbox_item(id,event_id) ON DELETE CASCADE
);
CREATE UNIQUE INDEX delivery_personal ON delivery(device_id,event_id) WHERE event_id IS NOT NULL;
CREATE UNIQUE INDEX delivery_daily ON delivery(device_id,digest_date) WHERE digest_date IS NOT NULL;
CREATE INDEX delivery_due ON delivery(status,due_at,deadline);
CREATE INDEX delivery_cleanup ON delivery(deadline);
