# asleep backend

Vercel Edge Function + Turso (libSQL) backing the asleep Android app's social
features: username/password auth, progress sync, weekly league and friends/kick.

The Android app stays fully offline when this backend is not reachable or its
URL is left at the `example.vercel.app` placeholder; everything here is
optional on the client.

## Architecture

- **Runtime:** Vercel Edge Function (`api/[[...path]].ts` — single catch-all
  that routes every request by URL path). Runs globally at the edge using the
  Fetch API + WebCrypto, same code shape as a Cloudflare Worker.
- **Database:** Turso (libSQL, SQLite dialect). Schema in `schema.sql`. The
  Edge Function talks to Turso directly over the libSQL HTTP API.
- **Auth:** PBKDF2-SHA256 password hashing (100k iterations), HS256 JWT
  sessions with a 30-day TTL. No external libraries — WebCrypto does
  everything.

## One-time setup

```bash
# 1. Create a Turso DB and get its URL + token:
turso db create asleep
turso db show asleep --url          # → libsql://asleep-<org>.turso.io
turso db tokens create asleep       # → eyJ...

# 2. Install deps + link your Vercel project:
cd backend
npm install
npx vercel login
npx vercel link                     # creates .vercel/project.json

# 3. Push the three secrets as Vercel environment variables.
#    Each command asks for the value interactively, so nothing hits the shell
#    history or the repo. Pick "Production, Preview, Development" for all.
npx vercel env add TURSO_URL
npx vercel env add TURSO_AUTH_TOKEN
npx vercel env add JWT_SECRET       # 32+ random bytes — `openssl rand -base64 32`

# 4. Apply the schema to Turso (read from a local .env for the Turso CLI):
cat > .env <<EOF
TURSO_URL=libsql://asleep-<org>.turso.io
TURSO_AUTH_TOKEN=eyJ...
EOF
npm run init-db

# 5. Deploy:
npm run deploy
# → https://asleep-<something>.vercel.app
```

Then in the Android app's `app/src/main/res/values/strings.xml`, replace
the `asleep_backend_base_url` string with the Vercel URL above **with the
`/api` suffix** (e.g. `https://asleep-xyz.vercel.app/api`) and rebuild.

## Local dev

```bash
npm run dev
# serves on http://127.0.0.1:3000 with live reload
# Vercel dev picks up env vars from .env.local — create one that mirrors the
# values you set with `vercel env add`, or run `vercel env pull .env.local`.
curl http://127.0.0.1:3000/api/health
```

## Routes

All paths prefixed with `/api` externally; the function sees them without.

| Method | Path | Auth | Body |
|---|---|---|---|
| GET | `/api/health` | — | — |
| POST | `/api/auth/register` | — | `{ username, password }` |
| POST | `/api/auth/login` | — | `{ username, password }` |
| POST | `/api/sync` | Bearer | `{ progress: { current_streak, best_streak, total_xp, gems, hearts } }` |
| GET | `/api/league/weekly` | Bearer | — |
| GET | `/api/friends` | Bearer | — |
| POST | `/api/friends/add` | Bearer | `{ username }` |
| POST | `/api/friends/kick` | Bearer | `{ username }` |

## Secrets cheat sheet

| Value | Where it lives | Who sees it |
|---|---|---|
| `TURSO_URL` | Vercel env var (encrypted at rest) | Only your Edge Function |
| `TURSO_AUTH_TOKEN` | Vercel env var | Only your Edge Function |
| `JWT_SECRET` | Vercel env var | Only your Edge Function |
| Backend URL (public) | `app/src/main/res/values/strings.xml` → APK | All app users (intentional) |
| User password | Hashed (PBKDF2) before storage in Turso | Not even you can recover it |
| User JWT | Android EncryptedSharedPreferences (Keystore-backed) | Only that device |

**Never** put `TURSO_*` or `JWT_SECRET` in Android code or in `vercel.json` /
`wrangler.toml` / any committed file — APKs and git history are public.

## Why Vercel vs Cloudflare Workers?

Both work with this exact same code (the Fetch API + WebCrypto is cross-runtime).
Pick whichever account you already have:

| | Vercel (current) | Cloudflare Workers |
|---|---|---|
| Free tier | 100k invocations/mo | 100k req/day |
| Edge runtime | Fetch + WebCrypto | Fetch + WebCrypto |
| Secrets | Vercel dashboard / `vercel env add` | `wrangler secret put` |
| Deploy | `vercel --prod` | `wrangler deploy` |
| Cold start | ~50–100ms | ~0–5ms |

To switch back to Workers: drop `api/[[...path]].ts` into `src/index.ts`,
replace the exported `handler` default with `export default { fetch }`, remove
the `export const config`, re-add a `wrangler.toml`. The handler logic is
identical.
