import http from "node:http";
import fs from "node:fs";
import path from "node:path";
import { fileURLToPath } from "node:url";

const __filename = fileURLToPath(import.meta.url);
const __dirname = path.dirname(__filename);
const PUBLIC_ROOT = path.resolve(__dirname);
const PORT = Number(process.env.PORT || 8080);

// Strictly allow only public web & PWA assets (never expose server.mjs, Dockerfile, package.json, or .env*)
const ALLOWED_FILES = new Set([
  "/index.html",
  "/manifest.webmanifest",
  "/sw.js",
  "/icons/icon-192.png",
  "/icons/icon-512.png",
  "/icons/icon-maskable-512.png",
  "/icons/apple-touch-icon.png"
]);

const MIME_TYPES = {
  ".html": "text/html; charset=utf-8",
  ".js": "application/javascript; charset=utf-8",
  ".mjs": "application/javascript; charset=utf-8",
  ".webmanifest": "application/manifest+json; charset=utf-8",
  ".json": "application/json; charset=utf-8",
  ".png": "image/png",
  ".jpg": "image/jpeg",
  ".svg": "image/svg+xml",
  ".css": "text/css; charset=utf-8"
};

function sendSecurityHeaders(res) {
  res.setHeader("X-Content-Type-Options", "nosniff");
  res.setHeader("Referrer-Policy", "strict-origin-when-cross-origin");
  res.setHeader("Permissions-Policy", "camera=(), microphone=(), geolocation=()");
}

const server = http.createServer((req, res) => {
  sendSecurityHeaders(res);

  if (req.method !== "GET" && req.method !== "HEAD") {
    res.writeHead(405, { "Content-Type": "text/plain; charset=utf-8" });
    res.end("Method Not Allowed");
    return;
  }

  const reqUrl = new URL(req.url || "/", `http://${req.headers.host || "localhost"}`);
  let pathname = reqUrl.pathname;

  if (pathname === "/healthz") {
    res.writeHead(200, { "Content-Type": "application/json; charset=utf-8" });
    res.end(JSON.stringify({ status: "ok", app: "Lucky Earning" }));
    return;
  }

  // Dynamically serve ONLY public Supabase browser config; NEVER expose GEMINI_API_KEY or SUPABASE_SERVICE_ROLE_KEY
  if (pathname === "/config.js") {
    const localConfigPath = path.resolve(PUBLIC_ROOT, "config.js");
    const envUrl = process.env.SUPABASE_URL || "";
    const envAnonKey = process.env.SUPABASE_ANON_KEY || process.env.SUPABASE_PUBLISHABLE_KEY || "";

    res.setHeader("Content-Type", "application/javascript; charset=utf-8");
    res.setHeader("Cache-Control", "no-store, max-age=0");

    if (envUrl && envAnonKey) {
      const publicConfig = {
        SUPABASE_URL: envUrl,
        SUPABASE_ANON_KEY: envAnonKey
      };
      res.writeHead(200);
      res.end(`window.LUCKY_CONFIG = ${JSON.stringify(publicConfig)};\n`);
      return;
    }

    if (fs.existsSync(localConfigPath)) {
      res.writeHead(200);
      fs.createReadStream(localConfigPath).pipe(res);
      return;
    }

    res.writeHead(200);
    res.end("window.LUCKY_CONFIG = {};\n");
    return;
  }

  if (pathname === "/") {
    pathname = "/index.html";
  }

  if (!ALLOWED_FILES.has(pathname)) {
    res.writeHead(404, { "Content-Type": "text/plain; charset=utf-8" });
    res.end("Not Found");
    return;
  }

  const resolvedPath = path.resolve(PUBLIC_ROOT, "." + pathname);
  if (!resolvedPath.startsWith(PUBLIC_ROOT + path.sep) || !fs.existsSync(resolvedPath)) {
    res.writeHead(404, { "Content-Type": "text/plain; charset=utf-8" });
    res.end("Not Found");
    return;
  }

  const ext = path.extname(resolvedPath);
  const contentType = MIME_TYPES[ext] || "application/octet-stream";

  if (pathname === "/sw.js") {
    res.setHeader("Cache-Control", "no-store, max-age=0");
    res.setHeader("Service-Worker-Allowed", "/");
  } else if (pathname === "/index.html") {
    res.setHeader("Cache-Control", "no-cache");
  } else {
    res.setHeader("Cache-Control", "public, max-age=86400");
  }

  res.writeHead(200, { "Content-Type": contentType });
  if (req.method === "HEAD") {
    res.end();
    return;
  }
  fs.createReadStream(resolvedPath).pipe(res);
});

server.listen(PORT, "0.0.0.0", () => {
  console.log(`Lucky Earning PWA listening on port ${PORT}`);
});
