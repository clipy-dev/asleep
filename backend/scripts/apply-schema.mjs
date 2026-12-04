#!/usr/bin/env node
// Apply backend/schema.sql to the Turso database named in the local .env.
// Reads TURSO_URL and TURSO_AUTH_TOKEN from the environment (or a `.env` file).
// Usage: `npm run init-db`.

import { readFileSync } from "node:fs";
import { createClient } from "@libsql/client";

function loadDotenv() {
  try {
    const text = readFileSync(".env", "utf8");
    for (const line of text.split("\n")) {
      const m = line.match(/^\s*([A-Z0-9_]+)\s*=\s*(.*?)\s*$/);
      if (!m) continue;
      let v = m[2];
      if (v.startsWith('"') && v.endsWith('"')) v = v.slice(1, -1);
      if (!process.env[m[1]]) process.env[m[1]] = v;
    }
  } catch { /* no .env is fine — env may already be set */ }
}

loadDotenv();

const url = process.env.TURSO_URL;
const authToken = process.env.TURSO_AUTH_TOKEN;
if (!url || !authToken) {
  console.error("Missing TURSO_URL or TURSO_AUTH_TOKEN. Set them in .env or the shell.");
  process.exit(1);
}

const schema = readFileSync(new URL("../schema.sql", import.meta.url), "utf8");
// Strip whole-line SQL comments BEFORE splitting, so CREATE statements that have a
// comment block above them aren't dropped wholesale by the "starts with --" filter.
const stripped = schema
  .split("\n")
  .filter(line => !/^\s*--/.test(line))
  .join("\n");
const statements = stripped
  .split(/;\s*(?:\n|$)/)
  .map(s => s.trim())
  .filter(s => s.length > 0);

const client = createClient({ url, authToken });
for (const stmt of statements) {
  console.log("→", stmt.split("\n")[0].slice(0, 60));
  await client.execute(stmt);
}
console.log(`\n✅ applied ${statements.length} statements`);
