import { Client } from "@modelcontextprotocol/sdk/client/index.js";
import { InMemoryTransport } from "@modelcontextprotocol/sdk/inMemory.js";
import { vi } from "vitest";
import { createServer } from "../src/server.js";

export const config = { apiUrl: "http://backend.test", user: "buyer1", httpPort: 0, httpHost: "127.0.0.1", timeoutMs: 1000 };

export type Route = { status?: number; body?: unknown; text?: string } | Error;

/** Boots the real MCP server in memory with a mocked fetch; `routes` maps "path?query" prefixes to responses. */
export async function setup(handler: (url: URL) => Route) {
  const fetchMock = vi.fn(async (input: URL | string | Request, _init?: RequestInit) => {
    const url = new URL(typeof input === "string" ? input : input instanceof URL ? input : input.url);
    const r = handler(url);
    if (r instanceof Error) throw r;
    const body = r.text ?? JSON.stringify(r.body ?? {});
    return new Response(body, { status: r.status ?? 200, headers: { "Content-Type": "application/json" } });
  });
  const server = createServer(config, fetchMock as unknown as typeof fetch);
  const [a, b] = InMemoryTransport.createLinkedPair();
  const client = new Client({ name: "test", version: "0" });
  await Promise.all([server.connect(a), client.connect(b)]);
  const call = async (name: string, args: Record<string, unknown> = {}) => {
    const res = await client.callTool({ name, arguments: args });
    const text = (res.content as { text: string }[])[0]!.text;
    return { isError: Boolean(res.isError), text, json: res.isError ? undefined : JSON.parse(text) };
  };
  return { client, call, fetchMock };
}
