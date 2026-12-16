CREATE TABLE rate_curve_point (
    date        TEXT NOT NULL,
    series      TEXT NOT NULL,
    tenor_years REAL NOT NULL,
    rate        REAL NOT NULL,
    PRIMARY KEY (date, series)
);

CREATE TABLE option_snapshot (
    symbol         TEXT NOT NULL,
    date           TEXT NOT NULL,
    spot           REAL NOT NULL,
    dividend_yield REAL,
    PRIMARY KEY (symbol, date)
);

CREATE TABLE option_snapshot_contract (
    symbol TEXT NOT NULL,
    date   TEXT NOT NULL,
    type   TEXT NOT NULL,
    strike REAL NOT NULL,
    expiry TEXT NOT NULL,
    bid    REAL NOT NULL,
    ask    REAL NOT NULL,
    PRIMARY KEY (symbol, date, type, strike, expiry),
    FOREIGN KEY (symbol, date) REFERENCES option_snapshot (symbol, date)
);
