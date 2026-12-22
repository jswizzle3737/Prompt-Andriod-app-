import express from "express";
import path from "node:path";
import { fileURLToPath } from "node:url";

const __filename = fileURLToPath(import.meta.url);
const __dirname = path.dirname(__filename);
const PUBLIC_DIR = path.join(__dirname, "public");

export function createApp() {
  const app = express();
  app.disable("x-powered-by");

  app.use((_req, res, next) => {
    res.setHeader("X-Content-Type-Options", "nosniff");
    res.setHeader("Referrer-Policy", "no-referrer");
    next();
  });

  app.get("/health", (_req, res) => {
    res.status(200).json({ status: "ok" });
  });

  app.use(
    express.static(PUBLIC_DIR, {
      extensions: ["html"],
      index: "index.html",
      etag: true,
      maxAge: 0
    })
  );

  // SPA rewrite fallback matching firebase.json
  app.use((req, res) => {
    if (req.method === "GET" || req.method === "HEAD") {
      res.sendFile(path.join(PUBLIC_DIR, "index.html"));
      return;
    }
    res.status(404).end();
  });

  return app;
}

const isDirectRun =
  process.argv[1] && path.resolve(process.argv[1]) === __filename;

if (isDirectRun) {
  const port = Number(process.env.PORT) || 3000;
  const host = "0.0.0.0";
  const app = createApp();
  app.listen(port, host, () => {
    console.log(`PromptOptimizer Companion listening on http://${host}:${port}`);
  });
}
