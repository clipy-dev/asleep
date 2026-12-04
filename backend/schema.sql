-- asleep backend schema (Turso / libSQL / SQLite dialect)
-- Applied by `npm run init-db` or manually via `turso db shell <name> < schema.sql`.

-- Users: one row per registered account. Password is stored as PBKDF2 (SHA-256,
-- 100000 iterations) salt + hash, both base64, concatenated by `:`.
CREATE TABLE IF NOT EXISTS users (
    id             INTEGER PRIMARY KEY AUTOINCREMENT,
    username       TEXT NOT NULL UNIQUE COLLATE NOCASE,
    password_hash  TEXT NOT NULL,
    created_at     INTEGER NOT NULL DEFAULT (strftime('%s', 'now'))
);

-- Progress: latest known snapshot per user, overwritten on each /sync. Kept flat
-- so the league query is a single pass over this table.
CREATE TABLE IF NOT EXISTS user_progress (
    user_id         INTEGER PRIMARY KEY REFERENCES users(id) ON DELETE CASCADE,
    current_streak  INTEGER NOT NULL DEFAULT 0,
    best_streak     INTEGER NOT NULL DEFAULT 0,
    total_xp        INTEGER NOT NULL DEFAULT 0,
    gems            INTEGER NOT NULL DEFAULT 0,
    hearts          INTEGER NOT NULL DEFAULT 5,
    updated_at      INTEGER NOT NULL DEFAULT (strftime('%s', 'now'))
);

-- Friendships: two-way edges. Adding a friend creates both (a,b) and (b,a) rows
-- so a kick from either direction lights up the other user's "kicked" feed.
CREATE TABLE IF NOT EXISTS friendships (
    user_id    INTEGER NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    friend_id  INTEGER NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    created_at INTEGER NOT NULL DEFAULT (strftime('%s', 'now')),
    PRIMARY KEY (user_id, friend_id)
);

-- Kicks: lightweight event log the client polls. Oldest records get cleaned up in /sync.
CREATE TABLE IF NOT EXISTS kicks (
    id          INTEGER PRIMARY KEY AUTOINCREMENT,
    from_user   INTEGER NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    to_user     INTEGER NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    created_at  INTEGER NOT NULL DEFAULT (strftime('%s', 'now'))
);
CREATE INDEX IF NOT EXISTS idx_kicks_to_user ON kicks(to_user, created_at DESC);

-- League weeks: computed on the fly from user_progress, so no separate table needed.
