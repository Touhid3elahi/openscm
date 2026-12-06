import { fetchLabelPdf } from "@/lib/api";

/**
 * Proxies a label PDF from the backend with the demo user from the cookie (a plain link cannot send the
 * X-Demo-User header). Served under /shipping/..., not /api/..., because next.config rewrites /api/* to the
 * backend before dynamic routes are matched. Every call is a print: the backend counts it and audits reissues.
 */
export async function labelResponse(kind: "package" | "shipment", id: string): Promise<Response> {
  const pdf = await fetchLabelPdf(kind, id);
  if (pdf === "not_found") return new Response("Not found", { status: 404 });
  if (pdf === "conflict") return new Response("Labels can only be printed for confirmed shipments", { status: 409 });
  if (pdf === null) return new Response("Backend unavailable", { status: 502 });
  const headers = new Headers({ "Content-Type": "application/pdf", "Cache-Control": "no-store" });
  if (pdf.contentDisposition) headers.set("Content-Disposition", pdf.contentDisposition);
  return new Response(pdf.body, { headers });
}
