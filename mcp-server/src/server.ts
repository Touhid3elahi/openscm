import { McpServer } from "@modelcontextprotocol/sdk/server/mcp.js";
import { z } from "zod";
import { ApiClient, ToolError } from "./client.js";
import type { Config } from "./config.js";
import { tools } from "./tools.js";

/** Builds an MCP server with all read-only OpenSCM tools. Pass a fetch to mock the backend in tests. */
export function createServer(config: Config, fetchImpl: typeof fetch = fetch): McpServer {
  const api = new ApiClient(config, fetchImpl);
  const server = new McpServer({ name: "openscm", version: "0.1.0" });
  for (const def of tools) {
    server.registerTool(
      def.name,
      {
        title: def.title,
        description: def.description,
        inputSchema: def.inputSchema,
        annotations: { readOnlyHint: true, destructiveHint: false, idempotentHint: true, openWorldHint: false },
      },
      async (args: unknown) => {
        try {
          const parsed = z.object(def.inputSchema).parse(args);
          const result = await def.run(api, parsed as never);
          return { content: [{ type: "text" as const, text: JSON.stringify(result) }] };
        } catch (e) {
          // Only ToolError messages are safe to show; anything else is a bug and gets a generic text (no stack).
          const message = e instanceof ToolError ? e.message : "Unexpected error while calling OpenSCM.";
          return { isError: true, content: [{ type: "text" as const, text: message }] };
        }
      },
    );
  }
  return server;
}
