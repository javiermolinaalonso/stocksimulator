CREATE TABLE real_ticker (
    id        TEXT    NOT NULL PRIMARY KEY,
    position  INTEGER NOT NULL UNIQUE,
    ticker    TEXT    NOT NULL,
    symbol    TEXT    NOT NULL,
    name      TEXT    NOT NULL,
    currency  TEXT
);

CREATE TABLE real_ticker_candle (
    ticker_id TEXT    NOT NULL REFERENCES real_ticker (id),
    date      TEXT    NOT NULL,
    open      REAL    NOT NULL,
    high      REAL    NOT NULL,
    low       REAL    NOT NULL,
    close     REAL    NOT NULL,
    volume    INTEGER NOT NULL,
    PRIMARY KEY (ticker_id, date)
);
