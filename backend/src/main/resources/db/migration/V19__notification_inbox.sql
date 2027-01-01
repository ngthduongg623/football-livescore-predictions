CREATE TABLE event_preference (
    account_id uuid REFERENCES user_account ON DELETE CASCADE,
    kind notification_kind NOT NULL,
    enabled boolean NOT NULL DEFAULT true,
    updated_at timestamptz NOT NULL DEFAULT now(),
    version bigint NOT NULL DEFAULT 0 CHECK (version >= 0),
    PRIMARY KEY (account_id,kind)
);
CREATE TABLE account_inbox (
    account_id uuid PRIMARY KEY REFERENCES user_account ON DELETE CASCADE,
    last_seq bigint NOT NULL DEFAULT 0 CHECK (last_seq >= 0)
);
CREATE TABLE read_operation (
    sid uuid REFERENCES login_session ON DELETE CASCADE,
    operation_id uuid NOT NULL,
    through_seq bigint NOT NULL CHECK (through_seq >= 0),
    PRIMARY KEY (sid,operation_id)
);
CREATE TABLE inbox_item (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    account_id uuid NOT NULL REFERENCES user_account ON DELETE CASCADE,
    event_id uuid NOT NULL REFERENCES football_event,
    created_at timestamptz NOT NULL DEFAULT now(),
    expires_at timestamptz NOT NULL DEFAULT now()+interval '720 hours',
    read_at timestamptz,
    seq bigint NOT NULL CHECK (seq > 0),
    CHECK (expires_at=created_at+interval '720 hours'),
    CHECK (read_at IS NULL OR (read_at>=created_at AND read_at<expires_at)),
    UNIQUE (account_id,event_id),
    UNIQUE (account_id,seq),
    UNIQUE (id,event_id)
);
CREATE INDEX inbox_unread ON inbox_item(account_id,expires_at) WHERE read_at IS NULL;
CREATE INDEX inbox_cleanup ON inbox_item(expires_at);
