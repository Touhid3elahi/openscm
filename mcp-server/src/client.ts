import type { Config } from "./config.js";

/** An error whose message is safe and short enough to show to an end user / LLM. */
export class ToolError extends Error {}

type Query = Record<string, string | number | undefined>;

export class ApiClient {
  constructor(
    private readonly config: Pick<Config, "apiUrl" | "user" | "timeoutMs">,
    private readonly fetchImpl: typeof fetch = fetch,
  ) {}

  /** GET a JSON resource; every failure becomes a ToolError with a short message. */
  async getJson<T = unknown>(path: string, query: Query = {}): Promise<T> {
    const text = await this.request(path, query, "application/json");
    try {
      return JSON.parse(text) as T;
    } catch {
      throw new ToolError("OpenSCM backend returned a response that is not valid JSON.");
    }
  }

  private async request(path: string, query: Query, accept: string): Promise<string> {
    const url = new URL(this.config.apiUrl + path);
    for (const [key, value] of Object.entries(query)) {
      if (value !== undefined && value !== "") url.searchParams.set(key, String(value));
    }
    let res: Response;
    try {
      res = await this.fetchImpl(url, {
        method: "GET",
        headers: { Accept: accept, "X-Demo-User": this.config.user },
        signal: AbortSignal.timeout(this.config.timeoutMs),
      });
    } catch (e) {
      const timedOut = e instanceof Error && (e.name === "TimeoutError" || e.name === "AbortError");
      throw new ToolError(
        timedOut
          ? `OpenSCM backend at ${this.config.apiUrl} did not answer in time.`
          : `OpenSCM backend is not reachable at ${this.config.apiUrl}. Is it running?`,
      );
    }
    const body = await res.text().catch(() => "");
    if (res.ok) return body;
    throw new ToolError(describeHttpError(res.status, body));
  }
}

function describeHttpError(status: number, body: string): string {
  const detail = problemDetail(body);
  if (status === 404) return `Not found${detail ? `: ${detail}` : ""}.`;
  if (status === 403) return `Access denied for this demo user${detail ? `: ${detail}` : ""}.`;
  if (status === 401) return "Not authenticated against the OpenSCM backend.";
  if (status >= 400 && status < 500) return `Request rejected by OpenSCM (HTTP ${status})${detail ? `: ${detail}` : ""}.`;
  return `OpenSCM backend error (HTTP ${status}). Try again later.`;
}

/** Pulls the human text out of a Spring ProblemDetail; never echoes arbitrary bodies (could be HTML/stack traces). */
function problemDetail(body: string): string | undefined {
  try {
    const parsed = JSON.parse(body) as { detail?: unknown; title?: unknown; code?: unknown };
    const text = typeof parsed.detail === "string" ? parsed.detail : typeof parsed.title === "string" ? parsed.title : undefined;
    if (!text) return undefined;
    const code = typeof parsed.code === "string" ? ` [${parsed.code}]` : "";
    return text.slice(0, 300) + code;
  } catch {
    return undefined;
  }
}
