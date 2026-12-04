# asleep backend

Cloudflare Workers + Turso (libSQL) backing the asleep Android app's social
features: username/password auth, progress sync, weekly league and friends/kick.

The Android app stays fully offline when this backend is not reachable or its
URL is left at the `example.workers.dev` placeholder; everything here is
optional on the client.

## Architecture

- **Runtime:** Cloudflare Workers (`src/index.ts`). One file, routes dispatched
  by path + method. CORS open to any origin so the Android client works without
  a preflight dance.
- **Database:** Turso (libSQL, SQLite dialect). Schema in `schema.sql`. One
  edit layer — the Worker talks to Turso directly over the libSQL HTTP API.
- **Auth:** PBKDF2-SHA256 password hashing (100k iterations), HS256 JWT
  sessions with a 30-day TTL. No libraries — Workers' built-in WebCrypto does
  everything.

## One-time setup

```bash
# 1. Create a Turso DB and get its URL + token:
turso db create asleep
turso db show asleep --url          # → libsql://asleep-<org>.turso.io
turso db tokens create asleep       # → eyJ...

# 2. Install deps and set Worker secrets:
cd backend
npm install
npx wrangler login
npx wrangler secret put TURSO_URL             # paste the libsql:// URL
npx wrangler secret put TURSO_AUTH_TOKEN      # paste the Turso token
npx wrangler secret put JWT_SECRET            # any 32+ random bytes

# 3. Apply the schema to Turso:
cat > .env <<EOF
TURSO_URL=libsql://asleep-<org>.turso.io
TURSO_AUTH_TOKEN=eyJ...
EOF
npm run init-db

# 4. Deploy:
npm run deploy
# → https://asleep-api.<your-subdomain>.workers.dev
```

Then in the Android app's `app/src/main/res/values/strings.xml`, replace
the `asleep_backend_base_url` string with the Worker URL above and rebuild.

## Local dev

```bash
npm run dev
# serves on http://127.0.0.1:8787 with live reload
curl http://127.0.0.1:8787/health
```

## Routes

| Method | Path | Auth | Body |
|---|---|---|---|
| GET | `/health` | — | — |
| POST | `/auth/register` | — | `{ username, password }` |
| POST | `/auth/login` | — | `{ username, password }` |
| POST | `/sync` | Bearer | `{ progress: { current_streak, best_streak, total_xp, gems, hearts } }` |
| GET | `/league/weekly` | Bearer | — |
| GET | `/friends` | Bearer | — |
| POST | `/friends/add` | Bearer | `{ username }` |
| POST | `/friends/kick` | Bearer | `{ username }` |

## Cost

Both Workers (100k requests/day) and Turso (500 databases / 1B row reads / 25M
row writes per month free tier) will easily cover a side project.
