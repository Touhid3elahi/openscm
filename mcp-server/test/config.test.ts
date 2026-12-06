import { describe, expect, it } from "vitest";
import { loadConfig } from "../src/config.js";

describe("loadConfig", () => {
  it("has safe defaults", () => {
    expect(loadConfig({})).toMatchObject({ apiUrl: "http://localhost:8081", user: "buyer1", httpHost: "127.0.0.1", httpPort: 3333 });
  });
  it("reads env and trims trailing slashes", () => {
    const c = loadConfig({ OPENSCM_API_URL: "http://x:9/", OPENSCM_USER: "approver1", OPENSCM_MCP_PORT: "4000" });
    expect(c).toMatchObject({ apiUrl: "http://x:9", user: "approver1", httpPort: 4000 });
  });
  it("falls back on an invalid port", () => {
    expect(loadConfig({ OPENSCM_MCP_PORT: "abc" }).httpPort).toBe(3333);
  });
});
