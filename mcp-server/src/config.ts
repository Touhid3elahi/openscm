export interface Config {
  apiUrl: string;
  user: string;
  httpPort: number;
  httpHost: string;
  timeoutMs: number;
}

/** Reads settings from the environment. Nothing secret lives here: the backend has no API keys yet. */
export function loadConfig(env: NodeJS.ProcessEnv = process.env): Config {
  const port = Number(env.OPENSCM_MCP_PORT ?? env.PORT ?? 3333);
  return {
    apiUrl: (env.OPENSCM_API_URL?.trim() || "http://localhost:8081").replace(/\/+$/, ""),
    user: env.OPENSCM_USER?.trim() || "buyer1",
    httpPort: Number.isInteger(port) && port >= 0 && port < 65536 ? port : 3333,
    httpHost: env.OPENSCM_MCP_HOST?.trim() || "127.0.0.1",
    timeoutMs: 15_000,
  };
}
