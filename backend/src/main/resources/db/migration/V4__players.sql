CREATE TABLE player (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    provider text NOT NULL,
    external_id bigint NOT NULL CHECK (external_id > 0),
    name text NOT NULL CHECK (btrim(name) <> ''),
    UNIQUE (provider, external_id)
);
