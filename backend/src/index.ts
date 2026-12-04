/**
 * asleep backend — Cloudflare Workers entrypoint.
 *
 * Routes:
 *   POST /auth/register   { username, password }           → { token, user: { username } }
 *   POST /auth/login      { username, password }           → { token, user: { username } }
 *   POST /sync            Bearer + { progress }            → { ok, server_time, kicks: [...] }
 *   GET  /league/weekly   Bearer                           → { entries: [...], you: { rank } }
 *   GET  /friends         Bearer                           → { friends: [...] }
 *   POST /friends/add     Bearer + { username }            → { ok }
 *   POST /friends/kick    Bearer + { username }            → { ok }
 *
 * Auth: username + password. Password hashed with PBKDF2-SHA256 (100k iterations) +
 * 16-byte random salt, stored as "<base64 salt>:<base64 hash>". Sessions are JWTs
 * (HS256) signed with env.JWT_SECRET; payload has { sub: userId, iat, exp (30d) }.
 */

import { createClient, type Client } from "@libsql/client";

interface Env {
  TURSO_URL: string;
  TURSO_AUTH_TOKEN: string;
  JWT_SECRET: string;
}

function json(data: unknown, init: ResponseInit = {}): Response {
  return new Response(JSON.stringify(data), {
    ...init,
    headers: {
      "content-type": "application/json; charset=utf-8",
      "access-control-allow-origin": "*",
      ...(init.headers ?? {}),
    },
  });
}

function err(status: number, message: string, code?: string): Response {
  return json({ error: message, code }, { status });
}

const CORS: HeadersInit = {
  "access-control-allow-origin": "*",
  "access-control-allow-methods": "GET, POST, OPTIONS",
  "access-control-allow-headers": "content-type, authorization",
  "access-control-max-age": "86400",
};

export default {
  async fetch(request: Request, env: Env): Promise<Response> {
    if (request.method === "OPTIONS") return new Response(null, { headers: CORS });

    const url = new URL(request.url);
    const path = url.pathname;

    try {
      const db = createClient({ url: env.TURSO_URL, authToken: env.TURSO_AUTH_TOKEN });

      if (path === "/health") return json({ ok: true, now: Date.now() });

      if (path === "/auth/register" && request.method === "POST") return registerHandler(request, db, env);
      if (path === "/auth/login"    && request.method === "POST") return loginHandler(request, db, env);

      // All remaining routes need a session token.
      const session = await requireSession(request, env);
      if (!session) return err(401, "missing or invalid token");

      if (path === "/sync" && request.method === "POST") return syncHandler(request, db, session);
      if (path === "/league/weekly" && request.method === "GET") return leagueHandler(db, session);
      if (path === "/friends" && request.method === "GET") return friendsListHandler(db, session);
      if (path === "/friends/add" && request.method === "POST") return addFriendHandler(request, db, session);
      if (path === "/friends/kick" && request.method === "POST") return kickFriendHandler(request, db, session);

      return err(404, "not found");
    } catch (e) {
      const msg = e instanceof Error ? e.message : String(e);
      console.error("unhandled error:", msg);
      return err(500, msg);
    }
  },
};

// -----------------------------------------------------------------------------
// Auth
// -----------------------------------------------------------------------------

interface Session {
  userId: number;
  username: string;
}

async function registerHandler(req: Request, db: Client, env: Env): Promise<Response> {
  const body = await parseJson<{ username?: string; password?: string }>(req);
  const username = (body.username ?? "").trim();
  const password = body.password ?? "";
  if (username.length < 3 || username.length > 32) return err(400, "username must be 3–32 chars");
  if (!/^[a-zA-Z0-9_.-]+$/.test(username)) return err(400, "username: letters, digits, _.- only");
  if (password.length < 6) return err(400, "password must be at least 6 chars");

  const existing = await db.execute({
    sql: "SELECT id FROM users WHERE username = ? COLLATE NOCASE",
    args: [username],
  });
  if (existing.rows.length > 0) return err(409, "username taken", "USERNAME_TAKEN");

  const hash = await hashPassword(password);
  const res = await db.execute({
    sql: "INSERT INTO users (username, password_hash) VALUES (?, ?)",
    args: [username, hash],
  });
  const userId = Number(res.lastInsertRowid ?? 0);
  // Seed empty progress row so later /league queries always see them.
  await db.execute({
    sql: "INSERT INTO user_progress (user_id) VALUES (?)",
    args: [userId],
  });
  const token = await signJwt({ sub: userId, username }, env.JWT_SECRET);
  return json({ token, user: { username } });
}

async function loginHandler(req: Request, db: Client, env: Env): Promise<Response> {
  const body = await parseJson<{ username?: string; password?: string }>(req);
  const username = (body.username ?? "").trim();
  const password = body.password ?? "";
  const row = await db.execute({
    sql: "SELECT id, username, password_hash FROM users WHERE username = ? COLLATE NOCASE",
    args: [username],
  });
  if (row.rows.length === 0) return err(401, "invalid credentials");
  const r = row.rows[0] as unknown as { id: number; username: string; password_hash: string };
  const ok = await verifyPassword(password, r.password_hash);
  if (!ok) return err(401, "invalid credentials");
  const token = await signJwt({ sub: r.id, username: r.username }, env.JWT_SECRET);
  return json({ token, user: { username: r.username } });
}

async function requireSession(req: Request, env: Env): Promise<Session | null> {
  const auth = req.headers.get("authorization");
  if (!auth || !auth.startsWith("Bearer ")) return null;
  const token = auth.slice(7).trim();
  const payload = await verifyJwt(token, env.JWT_SECRET);
  if (!payload) return null;
  return { userId: payload.sub as number, username: payload.username as string };
}

// -----------------------------------------------------------------------------
// Sync
// -----------------------------------------------------------------------------

async function syncHandler(req: Request, db: Client, session: Session): Promise<Response> {
  const body = await parseJson<{ progress?: Record<string, number> }>(req);
  const p = body.progress ?? {};
  await db.execute({
    sql: `INSERT INTO user_progress (user_id, current_streak, best_streak, total_xp, gems, hearts, updated_at)
          VALUES (?, ?, ?, ?, ?, ?, strftime('%s','now'))
          ON CONFLICT(user_id) DO UPDATE SET
            current_streak = excluded.current_streak,
            best_streak    = MAX(excluded.best_streak, user_progress.best_streak),
            total_xp       = MAX(excluded.total_xp, user_progress.total_xp),
            gems           = excluded.gems,
            hearts         = excluded.hearts,
            updated_at     = strftime('%s','now')`,
    args: [
      session.userId,
      Number(p.current_streak ?? 0),
      Number(p.best_streak ?? 0),
      Number(p.total_xp ?? 0),
      Number(p.gems ?? 0),
      Number(p.hearts ?? 5),
    ],
  });
  // Fetch pending kicks and purge them so the client sees each kick exactly once.
  const kicks = await db.execute({
    sql: `SELECT k.id, u.username AS from_username, k.created_at
          FROM kicks k JOIN users u ON u.id = k.from_user
          WHERE k.to_user = ? ORDER BY k.created_at ASC`,
    args: [session.userId],
  });
  if (kicks.rows.length > 0) {
    await db.execute({ sql: "DELETE FROM kicks WHERE to_user = ?", args: [session.userId] });
  }
  return json({
    ok: true,
    server_time: Date.now(),
    kicks: kicks.rows.map(r => ({
      from: (r as unknown as { from_username: string }).from_username,
      at: Number((r as unknown as { created_at: number }).created_at) * 1000,
    })),
  });
}

// -----------------------------------------------------------------------------
// League
// -----------------------------------------------------------------------------

async function leagueHandler(db: Client, session: Session): Promise<Response> {
  const rows = await db.execute({
    sql: `SELECT u.id, u.username, p.current_streak AS streak, p.total_xp AS xp
          FROM user_progress p JOIN users u ON u.id = p.user_id
          ORDER BY p.current_streak DESC, p.total_xp DESC
          LIMIT 50`,
  });
  const entries = rows.rows.map((r, i) => {
    const row = r as unknown as { id: number; username: string; streak: number; xp: number };
    return {
      rank: i + 1,
      username: row.username,
      streak: Number(row.streak ?? 0),
      xp: Number(row.xp ?? 0),
      is_you: row.id === session.userId,
    };
  });
  const you = entries.find(e => e.is_you);
  return json({
    entries,
    you: { rank: you?.rank ?? -1, streak: you?.streak ?? 0, xp: you?.xp ?? 0 },
  });
}

// -----------------------------------------------------------------------------
// Friends
// -----------------------------------------------------------------------------

async function friendsListHandler(db: Client, session: Session): Promise<Response> {
  const rows = await db.execute({
    sql: `SELECT u.username, p.current_streak AS streak, p.updated_at AS last_wake
          FROM friendships f
          JOIN users u ON u.id = f.friend_id
          LEFT JOIN user_progress p ON p.user_id = f.friend_id
          WHERE f.user_id = ?
          ORDER BY u.username ASC`,
    args: [session.userId],
  });
  const friends = rows.rows.map(r => {
    const row = r as unknown as { username: string; streak: number | null; last_wake: number | null };
    return {
      username: row.username,
      streak: Number(row.streak ?? 0),
      last_wake: Number(row.last_wake ?? 0),
    };
  });
  return json({ friends });
}

async function addFriendHandler(req: Request, db: Client, session: Session): Promise<Response> {
  const body = await parseJson<{ username?: string }>(req);
  const username = (body.username ?? "").trim();
  if (!username) return err(400, "username required");
  if (username.toLowerCase() === session.username.toLowerCase()) return err(400, "can't add yourself");
  const target = await db.execute({
    sql: "SELECT id FROM users WHERE username = ? COLLATE NOCASE",
    args: [username],
  });
  if (target.rows.length === 0) return err(404, "user not found");
  const targetId = Number((target.rows[0] as unknown as { id: number }).id);
  // Insert both edges — friendship is symmetric.
  await db.batch([
    { sql: "INSERT OR IGNORE INTO friendships (user_id, friend_id) VALUES (?, ?)", args: [session.userId, targetId] },
    { sql: "INSERT OR IGNORE INTO friendships (user_id, friend_id) VALUES (?, ?)", args: [targetId, session.userId] },
  ]);
  return json({ ok: true });
}

async function kickFriendHandler(req: Request, db: Client, session: Session): Promise<Response> {
  const body = await parseJson<{ username?: string }>(req);
  const username = (body.username ?? "").trim();
  if (!username) return err(400, "username required");
  const target = await db.execute({
    sql: "SELECT id FROM users WHERE username = ? COLLATE NOCASE",
    args: [username],
  });
  if (target.rows.length === 0) return err(404, "user not found");
  const targetId = Number((target.rows[0] as unknown as { id: number }).id);
  // Only kick if they're actually friends (either direction).
  const edge = await db.execute({
    sql: "SELECT 1 FROM friendships WHERE user_id = ? AND friend_id = ? LIMIT 1",
    args: [session.userId, targetId],
  });
  if (edge.rows.length === 0) return err(403, "not friends");
  await db.execute({
    sql: "INSERT INTO kicks (from_user, to_user) VALUES (?, ?)",
    args: [session.userId, targetId],
  });
  return json({ ok: true });
}

// -----------------------------------------------------------------------------
// Password hashing: PBKDF2-SHA256, 100k iterations, 16-byte salt, stored as
// "<base64 salt>:<base64 hash>" (both 24 chars of base64 given 16-byte salt and
// 32-byte hash).
// -----------------------------------------------------------------------------

async function hashPassword(password: string): Promise<string> {
  const salt = crypto.getRandomValues(new Uint8Array(16));
  const hash = await pbkdf2(password, salt);
  return `${toB64(salt)}:${toB64(hash)}`;
}

async function verifyPassword(password: string, stored: string): Promise<boolean> {
  const [saltB64, hashB64] = stored.split(":");
  if (!saltB64 || !hashB64) return false;
  const salt = fromB64(saltB64);
  const expected = fromB64(hashB64);
  const got = await pbkdf2(password, salt);
  return timingSafeEqual(expected, got);
}

async function pbkdf2(password: string, salt: Uint8Array): Promise<Uint8Array> {
  const key = await crypto.subtle.importKey(
    "raw",
    new TextEncoder().encode(password),
    "PBKDF2",
    false,
    ["deriveBits"]
  );
  const bits = await crypto.subtle.deriveBits(
    { name: "PBKDF2", hash: "SHA-256", salt, iterations: 100_000 },
    key,
    256
  );
  return new Uint8Array(bits);
}

function timingSafeEqual(a: Uint8Array, b: Uint8Array): boolean {
  if (a.length !== b.length) return false;
  let diff = 0;
  for (let i = 0; i < a.length; i++) diff |= a[i] ^ b[i];
  return diff === 0;
}

// -----------------------------------------------------------------------------
// JWT (HS256) — minimal implementation that doesn't depend on external libs,
// because Workers already has WebCrypto.
// -----------------------------------------------------------------------------

const JWT_EXP_SECONDS = 30 * 24 * 60 * 60; // 30 days

async function signJwt(payload: Record<string, unknown>, secret: string): Promise<string> {
  const header = { alg: "HS256", typ: "JWT" };
  const iat = Math.floor(Date.now() / 1000);
  const full = { ...payload, iat, exp: iat + JWT_EXP_SECONDS };
  const encoded = `${b64url(JSON.stringify(header))}.${b64url(JSON.stringify(full))}`;
  const sig = await hmacSha256(encoded, secret);
  return `${encoded}.${toB64Url(sig)}`;
}

async function verifyJwt(token: string, secret: string): Promise<Record<string, unknown> | null> {
  const parts = token.split(".");
  if (parts.length !== 3) return null;
  const [h, p, s] = parts;
  const signed = `${h}.${p}`;
  const expected = toB64Url(await hmacSha256(signed, secret));
  if (!timingSafeStringEqual(expected, s)) return null;
  const payload = JSON.parse(new TextDecoder().decode(fromB64Url(p))) as Record<string, unknown>;
  const exp = payload.exp as number | undefined;
  if (typeof exp === "number" && exp < Math.floor(Date.now() / 1000)) return null;
  return payload;
}

function timingSafeStringEqual(a: string, b: string): boolean {
  if (a.length !== b.length) return false;
  let diff = 0;
  for (let i = 0; i < a.length; i++) diff |= a.charCodeAt(i) ^ b.charCodeAt(i);
  return diff === 0;
}

async function hmacSha256(data: string, secret: string): Promise<Uint8Array> {
  const key = await crypto.subtle.importKey(
    "raw",
    new TextEncoder().encode(secret),
    { name: "HMAC", hash: "SHA-256" },
    false,
    ["sign"]
  );
  const sig = await crypto.subtle.sign("HMAC", key, new TextEncoder().encode(data));
  return new Uint8Array(sig);
}

// -----------------------------------------------------------------------------
// Encoding helpers
// -----------------------------------------------------------------------------

function toB64(bytes: Uint8Array): string {
  let s = "";
  for (let i = 0; i < bytes.length; i++) s += String.fromCharCode(bytes[i]);
  return btoa(s);
}
function fromB64(s: string): Uint8Array {
  const bin = atob(s);
  const out = new Uint8Array(bin.length);
  for (let i = 0; i < bin.length; i++) out[i] = bin.charCodeAt(i);
  return out;
}
function b64url(s: string): string {
  return toB64Url(new TextEncoder().encode(s));
}
function toB64Url(bytes: Uint8Array): string {
  return toB64(bytes).replace(/\+/g, "-").replace(/\//g, "_").replace(/=+$/, "");
}
function fromB64Url(s: string): Uint8Array {
  let b = s.replace(/-/g, "+").replace(/_/g, "/");
  while (b.length % 4) b += "=";
  return fromB64(b);
}

async function parseJson<T>(req: Request): Promise<T> {
  try {
    return (await req.json()) as T;
  } catch {
    return {} as T;
  }
}
