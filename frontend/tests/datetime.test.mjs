import assert from "node:assert/strict";
import { test } from "node:test";
import { formatJstTimestamp } from "../src/lib/datetime.ts";

test("formats a UTC instant as yyyy-MM-dd HH:mm:ss in Asia/Tokyo", () => {
  assert.equal(formatJstTimestamp("2026-11-18T12:00:00Z"), "2026-11-18 21:00:00");
});

test("rolls over to the next JST day for late UTC timestamps", () => {
  assert.equal(formatJstTimestamp("2026-11-18T15:00:00Z"), "2026-11-19 00:00:00");
});

test("formats a timestamp with an explicit offset", () => {
  assert.equal(formatJstTimestamp("2026-11-18T07:30:00+09:00"), "2026-11-18 07:30:00");
});
