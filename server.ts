import http from "node:http";
import path from "node:path";
import fs from "node:fs";
import express from "express";
import type { Request, Response } from "express";
import { createLufashBackendApp } from "./backend/src/server.mjs";

const PORT = Number(process.env.PORT || 3000);
const HOST = "0.0.0.0";
const IS_PRODUCTION = process.env.NODE_ENV === "production";

async function startServer(): Promise<void> {
  const app = express();
  app.disable("x-powered-by");

  // Mount the preserved Node.js Lufash AI 1.0.0 backend directly without pre-parsing JSON body
  // so videoGenerationRouter.mjs can enforce its own byte limits and stream handling.
  const lufashBackend = createLufashBackendApp();

  app.use("/api/v1", (req: Request, res: Response) => {
    req.url = req.originalUrl;
    void lufashBackend.handler(req as unknown as http.IncomingMessage, res as unknown as http.ServerResponse);
  });

  if (!IS_PRODUCTION) {
    const { createServer: createViteServer } = await import("vite");
    const vite = await createViteServer({
      server: { middlewareMode: true, hmr: false },
      appType: "spa",
    });
    app.use(vite.middlewares);
  } else {
    const distDir = path.resolve(process.cwd(), "dist");
    app.use(express.static(distDir));
    app.get("/{*splat}", (_req: Request, res: Response) => {
      const indexFile = path.join(distDir, "index.html");
      if (fs.existsSync(indexFile)) {
        res.sendFile(indexFile);
      } else {
        res.status(404).send("Build output not found. Run npm run build first.");
      }
    });
  }

  const server = http.createServer(app);
  server.listen(PORT, HOST, () => {
    console.log(`Lufash AI listening on http://${HOST}:${PORT} (${IS_PRODUCTION ? "production" : "development"})`);
  });
}

startServer().catch((err: unknown) => {
  console.error("Failed to start Lufash AI server:", err);
  process.exit(1);
});
