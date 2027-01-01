CREATE TABLE fixture_baseline (
    provider text NOT NULL CHECK (btrim(provider) <> ''),
    fixture_id bigint REFERENCES fixture,
    scope text CHECK (scope IN ('SCHEDULE','DETAIL')),
    revision bigint NOT NULL CHECK (revision >= 0),
    confirmed_at timestamptz NOT NULL,
    snapshot jsonb NOT NULL CHECK (jsonb_typeof(snapshot)='object'),
    PRIMARY KEY (provider, fixture_id, scope)
);

CREATE DOMAIN notification_kind AS text CHECK (VALUE IN (
    'REMINDER_15','START','SCORE','RED_CARD','PENALTY_AWARDED',
    'POSTPONED','CANCELLED','RESCHEDULED','FINISHED','CORRECTION'
));

CREATE TABLE football_event (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    fixture_id bigint NOT NULL REFERENCES fixture,
    provider text NOT NULL CHECK (btrim(provider) <> ''),
    scope text NOT NULL CHECK (scope IN ('SCHEDULE','DETAIL','REMINDER')),
    revision bigint NOT NULL CHECK (revision >= 0),
    kind notification_kind NOT NULL,
    event_key text NOT NULL CHECK (btrim(event_key) <> ''),
    confirmed_at timestamptz NOT NULL,
    received_at timestamptz NOT NULL DEFAULT clock_timestamp(),
    context jsonb NOT NULL CHECK (jsonb_typeof(context)='object' AND
        context ?& ARRAY['home','away','league','season','simulated']),
    before_state jsonb,
    after_state jsonb NOT NULL,
    corrects_id uuid,
    UNIQUE (provider,fixture_id,scope,event_key),
    UNIQUE (id,fixture_id),
    FOREIGN KEY (corrects_id,fixture_id) REFERENCES football_event(id,fixture_id),
    CHECK ((scope='REMINDER') = (kind='REMINDER_15'))
);
CREATE INDEX football_event_digest ON football_event(confirmed_at,fixture_id) WHERE kind='FINISHED';

CREATE TABLE reminder (
    fixture_id bigint REFERENCES fixture,
    kickoff_at timestamptz NOT NULL,
    due_at timestamptz NOT NULL CHECK (due_at = kickoff_at - interval '15 minutes'),
    status text NOT NULL DEFAULT 'PENDING' CHECK (status IN ('PENDING','SENT','CANCELLED')),
    PRIMARY KEY (fixture_id,kickoff_at)
);
CREATE INDEX reminder_due ON reminder(due_at) WHERE status='PENDING';
