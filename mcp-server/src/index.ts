#!/usr/bin/env node
import { createServer as createHttpServer } from "node:http";
import { StdioServerTransport } from "@modelcontextprotocol/sdk/server/stdio.js";
import { StreamableHTTPServerTransport } from "@modelcontextprotocol/sdk/server/streamableHttp.js";
import { loadConfig } from "./config.js";
import { createServer } from "./server.js";

const config = loadConfig();
const useHttp = process.argv.includes("--http") || process.env.OPENSCM_MCP_TRANSPORT === "http";

// stdout is the protocol channel in stdio mode: log to stderr only.
const log = (msg: string) => process.stderr.write(`[openscm-mcp] ${msg}\n`);

async function main() {
  if (!useHttp) {
    await createServer(config).connect(new StdioServerTransport());
    log(`stdio ready, backend ${config.apiUrl}, user ${config.user}`);
    return;
  }

  // Stateless Streamable HTTP: a fresh server + transport per request, endpoint POST /mcp.
  // NOTE: no authentication yet. Binds to 127.0.0.1 by default; do not expose it beyond localhost.
  const http = createHttpServer(async (req, res) => {
    if (req.url?.split("?")[0] !== "/mcp") {
      res.writeHead(404).end("Not found");
      return;
    }
    if (req.method !== "POST") {
      res.writeHead(405, { Allow: "POST" }).end("Method not allowed");
      return;
    }
    try {
      const body = await readJson(req);
      const server = createServer(config);
      const transport = new StreamableHTTPServerTransport({ sessionIdGenerator: undefined, enableJsonResponse: true });
      res.on("close", () => {
        void transport.close();
        void server.close();
      });
      await server.connect(transport);
      await transport.handleRequest(req, res, body);
    } catch {
      if (!res.headersSent) {
        res.writeHead(400, { "Content-Type": "application/json" });
        res.end(JSON.stringify({ jsonrpc: "2.0", error: { code: -32700, message: "Invalid request" }, id: null }));
      }
    }
  });
  http.listen(config.httpPort, config.httpHost, () => {
    log(`http listening on http://${config.httpHost}:${config.httpPort}/mcp (no auth), backend ${config.apiUrl}, user ${config.user}`);
  });
}

function readJson(req: import("node:http").IncomingMessage): Promise<unknown> {
  return new Promise((resolve, reject) => {
    const chunks: Buffer[] = [];
    let size = 0;
    req.on("data", (c: Buffer) => {
      size += c.length;
      if (size > 1_000_000) reject(new Error("too large"));
      else chunks.push(c);
    });
    req.on("end", () => {
      try {
        resolve(JSON.parse(Buffer.concat(chunks).toString("utf8")));
      } catch (e) {
        reject(e);
      }
    });
    req.on("error", reject);
  });
}

main().catch((e) => {
  log(`fatal: ${e instanceof Error ? e.message : "startup failed"}`);
  process.exit(1);
});
