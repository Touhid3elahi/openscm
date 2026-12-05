import { fetchEdiMessageRaw } from "@/lib/api";

/** Proxies the backend's raw X12 download so the browser never calls the backend directly. */
export async function GET(_request: Request, { params }: { params: Promise<{ id: string }> }) {
  const { id } = await params;
  const raw = await fetchEdiMessageRaw(id);
  if (raw === "not_found") {
    return new Response("Not found", { status: 404 });
  }
  if (raw === null) {
    return new Response("Backend unavailable", { status: 502 });
  }
  const headers = new Headers({ "Content-Type": "text/plain; charset=utf-8" });
  if (raw.contentDisposition) {
    headers.set("Content-Disposition", raw.contentDisposition);
  }
  return new Response(raw.body, { headers });
}
