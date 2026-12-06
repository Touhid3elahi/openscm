# OpenSCM MCP server (read-only)

A [Model Context Protocol](https://modelcontextprotocol.io) server that exposes OpenSCM to AI clients (Claude desktop, VS Code Copilot / Claude Code, MCP Inspector, later AWS Bedrock AgentCore Gateway). It talks **only to the OpenSCM REST API** (no database access, no backend imports) and offers **read-only tools**: nothing can be changed through it.

## Tools

| Tool | What it returns |
|---|---|
| `list_purchase_orders(status?, supplierCode?, page?, size?)` | Paged PO headers |
| `get_purchase_order(poNo)` | PO with lines, receipt progress per line, linked invoices and shipments |
| `list_invoices(status?, poNo?, page?, size?)` | Paged invoice headers |
| `get_invoice(id)` | Invoice with lines, per-line 3-way match evidence and `holdReasons` |
| `list_goods_receipts(poNo?, page?, size?)` | Paged goods receipts |
| `list_edi_messages(type?, status?, poNo?, page?, size?)` | Paged EDI message metadata (no payload). The backend has no status filter, so `status` filters the returned page only |
| `get_edi_message(id)` | Metadata, parse errors, parsed 856/810, 997 acknowledgment, raw X12 truncated to 4 KB (`rawPayloadTruncated`, `rawPayloadBytes`) |
| `supplier_performance(from?, to?)` | Supplier KPIs for an ISO date range (default last 90 days) |
| `summary_report()` | PO / invoice counts per status, EDI counts of the last 30 days |
| `get_audit_history(entityType, entityKey, page?, size?)` | Audit events of one entity (payloads cut to 500 chars) |

Lists are zero-based paged (`page`, `size` 1-50, default 20); null fields are dropped to keep answers small. Errors (backend down, 404, 4xx, 5xx, timeout) come back as a short tool error message, never a stack trace.

## Configuration (environment)

| Variable | Default | Meaning |
|---|---|---|
| `OPENSCM_API_URL` | `http://localhost:8081` | Backend base URL (matches `server.port` in the backend `application.yml`) |
| `OPENSCM_USER` | `buyer1` | Sent as `X-Demo-User` on every call (`buyer1`, `buyer2`, `approver1`, `supplier1`; `supplier1` only sees SUP001 data) |
| `OPENSCM_MCP_PORT` (or `PORT`) | `3333` | HTTP transport port |
| `OPENSCM_MCP_HOST` | `127.0.0.1` | HTTP transport bind address |
| `OPENSCM_MCP_TRANSPORT` | stdio | Set `http` (or pass `--http`) for Streamable HTTP |

No secrets are used or logged. Logs go to stderr (stdout is the protocol channel in stdio mode).

## Build and test

```bash
cd mcp-server
npm ci
npm run typecheck && npm test && npm run build
```

Requires Node 20+. Tests use vitest with a mocked `fetch`; no backend is needed.

## Run

Start the backend first (`cd backend && mvn spring-boot:run -Dspring-boot.run.profiles=dev,demo` gives demo data), then:

```bash
node dist/index.js            # stdio (what desktop clients launch)
node dist/index.js --http     # Streamable HTTP at http://127.0.0.1:3333/mcp (stateless, POST only)
```

> **Security:** the HTTP transport has **no authentication yet**. It binds to `127.0.0.1` by default; do not expose it on a network or set `OPENSCM_MCP_HOST=0.0.0.0` until auth is added (planned with the AgentCore Gateway deployment). The demo user header is not a security boundary.

## Claude desktop

Add to `claude_desktop_config.json` (use an absolute path to the built file):

```json
{
  "mcpServers": {
    "openscm": {
      "command": "node",
      "args": ["D:/OpenSCM/mcp-server/dist/index.js"],
      "env": {
        "OPENSCM_API_URL": "http://localhost:8081",
        "OPENSCM_USER": "buyer1"
      }
    }
  }
}
```

Restart Claude desktop after editing.

## VS Code (Copilot / Claude Code)

`.vscode/mcp.json` is committed at the repo root and starts the built server over stdio (run `npm run build` first). Open the repo in VS Code and start the `openscm` server from the MCP servers list.

## MCP Inspector

```bash
cd mcp-server
npm run build
npm run inspector      # = npx @modelcontextprotocol/inspector node dist/index.js
```

The Inspector prints a local URL; open it, click **Connect**, then **Tools** > **List Tools** and run any tool. Set environment variables (`OPENSCM_API_URL`, `OPENSCM_USER`) in the Inspector's left panel. For the HTTP transport start `node dist/index.js --http`, then choose transport "Streamable HTTP" and URL `http://127.0.0.1:3333/mcp`.

## Example questions

- "Why is invoice 3 on hold?" (`get_invoice` -> `holdReasons`, then `get_audit_history` for who did what)
- "Which POs from SUP001 are late?" (`list_purchase_orders` for SUP001, `get_purchase_order` for receipt progress vs requested delivery date; `supplier_performance` for on-time rate)
- "Explain the failed 856 from today." (`list_edi_messages` type 856, status FAILED, then `get_edi_message` for errors and the raw X12)
- "What is the state of PO-... : received, invoiced, shipped?"
- "Give me an overview of open work: POs and invoices per status."

## Not in this task

Write tools (approve / reject / release hold) will come later with explicit confirmation; authentication and the AWS Bedrock AgentCore deployment are on the roadmap.
