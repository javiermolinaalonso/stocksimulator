CREATE TABLE scheduled_event (
    id            TEXT NOT NULL PRIMARY KEY,
    ticker_id     TEXT NOT NULL REFERENCES real_ticker (id),
    date          TEXT NOT NULL,
    type          TEXT NOT NULL,
    expected_move REAL NOT NULL
);

CREATE INDEX scheduled_event_by_ticker ON scheduled_event (ticker_id);
