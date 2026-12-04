const JST_TIMESTAMP_FORMATTER = new Intl.DateTimeFormat("sv-SE", {
  timeZone: "Asia/Tokyo",
  year: "numeric",
  month: "2-digit",
  day: "2-digit",
  hour: "2-digit",
  minute: "2-digit",
  second: "2-digit",
  hour12: false,
});

/** Formats an ISO-8601 instant/timestamp as "yyyy-MM-dd HH:mm:ss" in Asia/Tokyo. */
export function formatJstTimestamp(occurredAt: string): string {
  return JST_TIMESTAMP_FORMATTER.format(new Date(occurredAt));
}
