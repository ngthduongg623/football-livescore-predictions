CREATE TABLE user_account (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    email_key text NOT NULL UNIQUE CHECK (email_key <> '' AND email_key = lower(btrim(email_key))),
    password_hash text CHECK (password_hash <> ''),
    verified_at timestamptz,
    created_at timestamptz NOT NULL DEFAULT now(),
    CHECK ((verified_at IS NULL) = (password_hash IS NULL))
);

CREATE TABLE login_session (
    sid uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    account_id uuid NOT NULL REFERENCES user_account,
    view_id uuid NOT NULL UNIQUE DEFAULT gen_random_uuid(),
    issued_at timestamptz NOT NULL,
    expires_at timestamptz NOT NULL CHECK (expires_at > issued_at),
    revoked_at timestamptz
);
CREATE INDEX session_owner ON login_session(account_id, expires_at);
CREATE INDEX session_expiry ON login_session(expires_at);

CREATE TABLE mail_job (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    account_id uuid NOT NULL REFERENCES user_account,
    purpose text NOT NULL CHECK (purpose IN ('VERIFY','RESET')),
    state text NOT NULL DEFAULT 'QUEUED' CHECK (state IN ('QUEUED','LEASED','SENT','RETRY','FAILED','CANCELLED')),
    attempts integer NOT NULL DEFAULT 0 CHECK (attempts >= 0),
    next_try_at timestamptz NOT NULL DEFAULT now(),
    lease_until timestamptz,
    generation bigint GENERATED ALWAYS AS IDENTITY UNIQUE,
    UNIQUE (id, account_id, purpose),
    CHECK ((state = 'LEASED') = (lease_until IS NOT NULL))
);
CREATE INDEX mail_due ON mail_job(state, next_try_at);
CREATE UNIQUE INDEX one_open_job ON mail_job(account_id, purpose)
    WHERE state IN ('QUEUED','LEASED','RETRY');

CREATE TABLE mail_challenge (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    account_id uuid NOT NULL REFERENCES user_account,
    purpose text NOT NULL,
    job_id uuid NOT NULL,
    attempt_no integer NOT NULL CHECK (attempt_no > 0),
    token_hash bytea NOT NULL UNIQUE CHECK (octet_length(token_hash) = 32),
    expires_at timestamptz NOT NULL,
    consumed_at timestamptz,
    invalidated_at timestamptz,
    state text NOT NULL CHECK (state IN ('PENDING','ACTIVE','CONSUMED','INVALIDATED')),
    FOREIGN KEY (job_id, account_id, purpose) REFERENCES mail_job(id, account_id, purpose),
    UNIQUE (job_id, attempt_no),
    CHECK ((state = 'CONSUMED') = (consumed_at IS NOT NULL)),
    CHECK ((state = 'INVALIDATED') = (invalidated_at IS NOT NULL))
);
CREATE UNIQUE INDEX one_active_code ON mail_challenge(account_id, purpose) WHERE state = 'ACTIVE';
CREATE INDEX code_owner ON mail_challenge(account_id, purpose, expires_at);

CREATE TABLE auth_limit (
    scope text NOT NULL,
    key_hash bytea NOT NULL,
    window_start timestamptz NOT NULL,
    count integer NOT NULL CHECK (count >= 0),
    PRIMARY KEY (scope, key_hash, window_start)
);

CREATE TABLE favorite_team (
    account_id uuid REFERENCES user_account,
    team_id bigint REFERENCES team,
    created_at timestamptz NOT NULL DEFAULT now(),
    PRIMARY KEY (account_id, team_id)
);
CREATE TABLE favorite_fixture (
    account_id uuid REFERENCES user_account,
    fixture_id bigint REFERENCES fixture,
    created_at timestamptz NOT NULL DEFAULT now(),
    PRIMARY KEY (account_id, fixture_id)
);
